package com.academy.lms.member;

import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.common.PhoneNumbers;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.MemberDtos.CreateStudentRequest;
import com.academy.lms.member.MemberDtos.CreateTeacherRequest;
import com.academy.lms.member.MemberDtos.MemberResponse;
import com.academy.lms.member.MemberDtos.PasswordResetResult;
import com.academy.lms.member.MemberDtos.RenameStudentRequest;
import com.academy.lms.member.MemberDtos.TeacherRow;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);
    /** 비밀번호를 잊은 학생에게 주는 초기 비밀번호. 학생이 로그인하면 바꾸라는 안내가 뜬다 */
    private static final String RESET_PASSWORD = "a1234567";

    private final MemberRepository memberRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final PasswordEncoder passwordEncoder;
    private final HotCaches caches;

    public MemberService(MemberRepository memberRepository, EnrollmentRepository enrollmentRepository,
                         PasswordEncoder passwordEncoder, HotCaches caches) {
        this.memberRepository = memberRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.passwordEncoder = passwordEncoder;
        this.caches = caches;
    }

    /** 학생 계정은 선생님이나 관리자가 만들고 초기 비밀번호를 알려 준다 */
    public MemberResponse createStudent(CreateStudentRequest request) {
        ensureLoginIdAvailable(request.loginId());
        String phone = request.phone() == null || request.phone().isBlank() ? null : PhoneNumbers.mobile(request.phone());
        Member student = Member.student(request.loginId(), passwordEncoder.encode(request.initialPassword()),
                request.name(), phone, request.guardianConsentAt());
        return MemberResponse.from(memberRepository.save(student));
    }

    public MemberResponse createTeacher(CreateTeacherRequest request) {
        ensureLoginIdAvailable(request.loginId());
        Member teacher = Member.teacher(request.loginId(), passwordEncoder.encode(request.initialPassword()),
                request.name(), request.email());
        return MemberResponse.from(memberRepository.save(teacher));
    }

    @Transactional(readOnly = true)
    public List<TeacherRow> teachers() {
        return memberRepository.findByRoleAndActiveTrueOrderByNameAscIdAsc(Role.TEACHER).stream()
                .map(TeacherRow::from)
                .toList();
    }

    public MemberResponse renameStudent(Long studentId, RenameStudentRequest request, AuthMember me) {
        Member student = managedStudent(studentId, me);
        student.rename(request.name().strip());
        caches.onStudentRenamed(studentId);
        return MemberResponse.from(student);
    }

    public PasswordResetResult resetStudentPassword(Long studentId, AuthMember me) {
        Member student = managedStudent(studentId, me);
        student.resetPassword(passwordEncoder.encode(RESET_PASSWORD));
        caches.onPasswordChanged(studentId);
        log.info("학생 비밀번호 초기화: studentId={} by={} ({})", studentId, me.id(), me.role());
        return new PasswordResetResult(RESET_PASSWORD);
    }

    /**
     * 내가 관리하는 학생: 관리자는 모든 학생, 선생님은 내 반(삭제되지 않은 반)에 등록된 학생만.
     * 조건이 안 맞으면 학생이 있는지조차 알 수 없게 404 를 돌려준다.
     */
    private Member managedStudent(Long studentId, AuthMember me) {
        boolean allowed = me.isAdmin() || (me.isTeacher()
                && !enrollmentRepository.findClassroomNamesTaughtBy(studentId, me.id()).isEmpty());
        if (!allowed) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return memberRepository.findById(studentId)
                .filter(m -> m.getRole() == Role.STUDENT)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    private void ensureLoginIdAvailable(String loginId) {
        if (memberRepository.existsByLoginId(loginId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_LOGIN_ID);
        }
    }
}
