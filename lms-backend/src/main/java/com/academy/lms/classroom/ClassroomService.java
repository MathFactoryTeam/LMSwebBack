package com.academy.lms.classroom;

import com.academy.lms.classroom.ClassroomDtos.ClassroomResponse;
import com.academy.lms.classroom.ClassroomDtos.CreateClassroomRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollResult;
import com.academy.lms.classroom.ClassroomDtos.StudentRow;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.member.Role;
import com.academy.lms.signup.SignupRequestRepository;
import com.academy.lms.signup.SignupStatus;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ClassroomService {

    private final ClassroomRepository classroomRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final MemberRepository memberRepository;
    private final AccessGuard guard;
    private final SignupRequestRepository signupRepository;
    private final HotCaches caches;
    private final Clock clock;

    public ClassroomService(ClassroomRepository classroomRepository, EnrollmentRepository enrollmentRepository,
                            MemberRepository memberRepository, AccessGuard guard,
                            SignupRequestRepository signupRepository, HotCaches caches, Clock clock) {
        this.classroomRepository = classroomRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.memberRepository = memberRepository;
        this.guard = guard;
        this.signupRepository = signupRepository;
        this.caches = caches;
        this.clock = clock;
    }

    public ClassroomResponse create(CreateClassroomRequest request, AuthMember me) {
        if (!me.isTeacher()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Member teacher = memberRepository.findById(me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        Classroom classroom = classroomRepository.save(new Classroom(request.name(), teacher));
        caches.onClassroomListChanged();
        return ClassroomResponse.from(classroom);
    }

    /**
     * 반 삭제. 숙제, 제출, 질문 기록은 지우지 않고 반만 숨긴다(소프트 삭제).
     * 학생과 선생님 모두 이 반의 화면에 더 이상 들어올 수 없고, 대기 중인 가입 요청은 거절 처리된다.
     */
    public void delete(Long classroomId, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        LocalDateTime now = LocalDateTime.now(clock);
        classroom.softDelete(now);
        signupRepository.rejectPendingInClassroom(classroomId, me.id(), now,
                SignupStatus.PENDING, SignupStatus.REJECTED);
        caches.onClassroomDeleted(classroomId);
    }

    @Transactional(readOnly = true)
    public List<ClassroomResponse> list(AuthMember me) {
        List<Classroom> classrooms = switch (me.role()) {
            case TEACHER -> classroomRepository.findByTeacherId(me.id());
            case STUDENT -> classroomRepository.findEnrolledBy(me.id());
            case ADMIN -> classroomRepository.findAllWithTeacher();
        };
        return classrooms.stream().map(ClassroomResponse::from).toList();
    }

    /** 로그인 아이디 목록으로 학생을 등록한다. 이미 등록된 학생과 없는 아이디는 따로 알려 준다. */
    public EnrollResult enroll(Long classroomId, EnrollRequest request, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        Set<String> requested = new LinkedHashSet<>(request.loginIds());
        Map<String, Member> students = memberRepository.findByLoginIdInAndRole(requested, Role.STUDENT).stream()
                .collect(Collectors.toMap(Member::getLoginId, Function.identity()));
        Set<Long> enrolledIds = enrollmentRepository.findStudentIds(classroomId);

        int enrolled = 0;
        List<String> already = new ArrayList<>();
        List<String> notFound = new ArrayList<>();
        for (String loginId : requested) {
            Member student = students.get(loginId);
            if (student == null) {
                notFound.add(loginId);
            } else if (enrolledIds.contains(student.getId())) {
                already.add(loginId);
            } else {
                enrollmentRepository.save(new Enrollment(classroom, student));
                caches.onEnrollmentChanged(classroomId, student.getId());
                enrolled++;
            }
        }
        return new EnrollResult(enrolled, already, notFound);
    }

    @Transactional(readOnly = true)
    public List<StudentRow> students(Long classroomId, AuthMember me) {
        guard.ownedClassroom(classroomId, me);
        return enrollmentRepository.findWithStudentByClassroomId(classroomId).stream()
                .map(enrollment -> StudentRow.from(enrollment.getStudent()))
                .toList();
    }
}
