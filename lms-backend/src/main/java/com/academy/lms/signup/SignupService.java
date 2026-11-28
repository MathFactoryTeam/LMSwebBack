package com.academy.lms.signup;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.classroom.ClassroomRepository;
import com.academy.lms.classroom.Enrollment;
import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.classroom.PublicClassroom;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.common.PhoneNumbers;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.notification.NotificationType;
import com.academy.lms.notification.TargetType;
import com.academy.lms.signup.SignupDtos.ApproveForm;
import com.academy.lms.signup.SignupDtos.SignupForm;
import com.academy.lms.signup.SignupDtos.SignupRequestView;
import com.academy.lms.signup.SignupDtos.SignupResult;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 학생이 아이디, 비밀번호, 반, 이름, 휴대폰 번호로 가입을 요청하면 그 반 담당 선생님이 승인하거나 거절한다.
 * 승인하면 회원 계정과 수강 등록이 함께 만들어진다.
 */
@Service
public class SignupService {

    private static final String PUBLIC_LIST_KEY = "all";

    private final SignupRequestRepository signupRepository;
    private final ClassroomRepository classroomRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final HotCaches caches;
    private final ReadTx readTx;
    private final TransactionTemplate writeTx;
    private final Clock clock;

    public SignupService(SignupRequestRepository signupRepository, ClassroomRepository classroomRepository,
                         EnrollmentRepository enrollmentRepository, MemberRepository memberRepository,
                         PasswordEncoder passwordEncoder, NotificationService notificationService,
                         HotCaches caches, ReadTx readTx, PlatformTransactionManager transactionManager,
                         Clock clock) {
        this.signupRepository = signupRepository;
        this.classroomRepository = classroomRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.caches = caches;
        this.readTx = readTx;
        this.writeTx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 가입 화면의 반 선택 목록 (캐시) */
    public List<PublicClassroom> publicClassrooms() {
        return caches.publicClassrooms().get(PUBLIC_LIST_KEY, k -> readTx.run(classroomRepository::findPublicList));
    }

    /** BCrypt 해시는 트랜잭션을 열기 전에 만든다 (그동안 DB 커넥션을 잡지 않게) */
    public SignupResult signup(SignupForm form) {
        String phone = PhoneNumbers.mobile(form.phone());
        String passwordHash = passwordEncoder.encode(form.password());
        return writeTx.execute(status -> saveRequest(form, phone, passwordHash));
    }

    private SignupResult saveRequest(SignupForm form, String phone, String passwordHash) {
        Classroom classroom = classroomRepository.findWithTeacherById(form.classroomId())
                .filter(c -> !c.isDeleted())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (memberRepository.existsByLoginId(form.loginId())
                || signupRepository.existsByLoginIdAndStatus(form.loginId(), SignupStatus.PENDING)) {
            throw new BusinessException(ErrorCode.DUPLICATE_LOGIN_ID);
        }
        SignupRequest request = signupRepository.save(new SignupRequest(form.loginId(),
                passwordHash, form.name().strip(), phone, classroom));

        notificationService.notify(classroom.getTeacher().getId(), NotificationType.SIGNUP_REQUESTED,
                TargetType.SIGNUP_REQUEST, request.getId(),
                "%s 학생이 '%s' 반 가입을 요청했습니다.".formatted(request.getName(), classroom.getName()),
                EmailPolicy.DIGEST);
        return new SignupResult(request.getId(), request.getStatus());
    }

    /** 선생님은 담당 반의 대기 요청만, 관리자는 전체를 본다 */
    @Transactional(readOnly = true)
    public List<SignupRequestView> pending(AuthMember me) {
        List<SignupRequest> requests = switch (me.role()) {
            case TEACHER -> signupRepository.findForTeacher(me.id(), SignupStatus.PENDING);
            case ADMIN -> signupRepository.findAllByStatus(SignupStatus.PENDING);
            case STUDENT -> throw new BusinessException(ErrorCode.FORBIDDEN);
        };
        return requests.stream().map(SignupRequestView::from).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount(AuthMember me) {
        return me.isTeacher() ? signupRepository.countForTeacher(me.id(), SignupStatus.PENDING) : 0;
    }

    @Transactional
    public SignupRequestView approve(Long requestId, ApproveForm form, AuthMember me) {
        SignupRequest request = ownedPendingRequest(requestId, me);
        if (memberRepository.existsByLoginId(request.getLoginId())) {
            throw new BusinessException(ErrorCode.DUPLICATE_LOGIN_ID);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime consentAt = form != null && Boolean.TRUE.equals(form.guardianConsentConfirmed()) ? now : null;
        Member student = memberRepository.save(Member.student(request.getLoginId(), request.getPasswordHash(),
                request.getName(), request.getPhone(), consentAt));
        Classroom classroom = request.getClassroom();
        enrollmentRepository.save(new Enrollment(classroom, student));
        request.approve(student.getId(), me.id(), now);

        caches.onEnrollmentChanged(classroom.getId(), student.getId());
        return SignupRequestView.from(request);
    }

    @Transactional
    public SignupRequestView reject(Long requestId, AuthMember me) {
        SignupRequest request = ownedPendingRequest(requestId, me);
        request.reject(me.id(), LocalDateTime.now(clock));
        return SignupRequestView.from(request);
    }

    /** 로그인 실패 시 승인 대기 안내를 위해 쓴다. 비밀번호 비교는 호출한 쪽에서 트랜잭션 밖에서 한다 */
    @Transactional(readOnly = true)
    public Optional<String> pendingPasswordHash(String loginId) {
        return signupRepository.findFirstByLoginIdAndStatusOrderByIdDesc(loginId, SignupStatus.PENDING)
                .map(SignupRequest::getPasswordHash);
    }

    private SignupRequest ownedPendingRequest(Long requestId, AuthMember me) {
        SignupRequest request = signupRepository.findWithClassroomById(requestId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        Classroom classroom = request.getClassroom();
        boolean owner = me.isAdmin() || (me.isTeacher() && classroom.isTaughtBy(me.id()));
        if (!owner || classroom.isDeleted()) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (!request.isPending()) {
            throw new BusinessException(ErrorCode.SIGNUP_ALREADY_DECIDED);
        }
        return request;
    }
}
