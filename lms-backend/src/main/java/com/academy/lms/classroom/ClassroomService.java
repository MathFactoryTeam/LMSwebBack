package com.academy.lms.classroom;

import com.academy.lms.classroom.ClassroomDtos.CandidatePage;
import com.academy.lms.classroom.ClassroomDtos.CandidateRow;
import com.academy.lms.classroom.ClassroomDtos.ClassroomResponse;
import com.academy.lms.classroom.ClassroomDtos.CreateClassroomRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollResult;
import com.academy.lms.classroom.ClassroomDtos.RenameClassroomRequest;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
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

    /** 반 이름 바꾸기. 이미 보낸 알림 문구에는 예전 이름이 그대로 남는다 */
    public ClassroomResponse rename(Long classroomId, RenameClassroomRequest request, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        classroom.rename(request.name().strip());
        caches.onClassroomRenamed(classroomId);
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

    private static final int CANDIDATE_LIMIT = 50;

    /**
     * 반에 넣을 학생 고르기. 가입된 활성 학생 중 이 반에 아직 없는 학생을 이름순으로 최대 50명 돌려준다.
     * from 은 "내 다른 반 학생만" 거르기용이며, 내 반이 아니면 404 (다른 선생님 반 명단을 볼 수 없게).
     */
    @Transactional(readOnly = true)
    public CandidatePage candidates(Long classroomId, String query, Long fromClassroomId, AuthMember me) {
        guard.ownedClassroom(classroomId, me);
        if (fromClassroomId != null) {
            guard.ownedClassroom(fromClassroomId, me);
        }
        String keyword = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        String pattern = "%" + keyword.replace("\\", "").replace("%", "").replace("_", "") + "%";
        List<Member> found = memberRepository.findCandidates(Role.STUDENT, pattern, classroomId, fromClassroomId,
                PageRequest.of(0, CANDIDATE_LIMIT + 1));
        boolean hasMore = found.size() > CANDIDATE_LIMIT;
        List<Member> page = hasMore ? found.subList(0, CANDIDATE_LIMIT) : found;

        Map<Long, List<String>> classNames = new HashMap<>();
        if (!page.isEmpty()) {
            List<Long> ids = page.stream().map(Member::getId).toList();
            for (Object[] row : enrollmentRepository.findClassroomNamesOfStudents(ids, me.id())) {
                classNames.computeIfAbsent((Long) row[0], k -> new ArrayList<>()).add((String) row[1]);
            }
        }
        List<CandidateRow> items = page.stream()
                .map(m -> new CandidateRow(m.getId(), m.getLoginId(), m.getName(), classNames.getOrDefault(m.getId(), List.of())))
                .toList();
        return new CandidatePage(items, hasMore);
    }

    /**
     * 학생 내보내기. 수강 등록만 지우고 계정, 제출, 피드백, 질문 기록은 남긴다.
     * 내보낸 뒤에는 이 반의 숙제, 강의, 질문 화면에 들어올 수 없다 (캐시도 커밋 뒤에 비운다).
     * 다시 넣으려면 학생 추가에서 아이디로 등록하면 된다.
     */
    public void removeStudent(Long classroomId, Long studentId, AuthMember me) {
        guard.ownedClassroom(classroomId, me);
        if (enrollmentRepository.deleteByClassroomAndStudent(classroomId, studentId) == 0) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        caches.onEnrollmentChanged(classroomId, studentId);
    }

    @Transactional(readOnly = true)
    public List<StudentRow> students(Long classroomId, AuthMember me) {
        guard.ownedClassroom(classroomId, me);
        return enrollmentRepository.findWithStudentByClassroomId(classroomId).stream()
                .map(enrollment -> StudentRow.from(enrollment.getStudent()))
                .toList();
    }
}
