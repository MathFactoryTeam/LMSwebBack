package com.academy.lms.global.access;

import com.academy.lms.classroom.ClassroomInfo;
import com.academy.lms.classroom.ClassroomRepository;
import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.HomeworkInfo;
import com.academy.lms.homework.HomeworkRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Component;

/**
 * 캐시를 이용한 조회용 권한 검사. AccessGuard 와 규칙은 같고, 엔티티 대신 캐시된 값을 쓴다.
 * 새로고침이 몰려도 수강 여부와 반 정보는 메모리에서 바로 확인한다.
 * 트랜잭션을 걸지 않으므로 캐시에 있으면 DB 커넥션을 쓰지 않는다.
 */
@Component
public class ReadAccess {

    private final HotCaches caches;
    private final ReadTx readTx;
    private final ClassroomRepository classroomRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final HomeworkRepository homeworkRepository;

    public ReadAccess(HotCaches caches, ReadTx readTx, ClassroomRepository classroomRepository,
                      EnrollmentRepository enrollmentRepository, HomeworkRepository homeworkRepository) {
        this.caches = caches;
        this.readTx = readTx;
        this.classroomRepository = classroomRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.homeworkRepository = homeworkRepository;
    }

    public boolean isEnrolled(Long classroomId, Long studentId) {
        return caches.enrollment().get(HotCaches.key(classroomId, studentId),
                k -> enrollmentRepository.existsByClassroomIdAndStudentId(classroomId, studentId));
    }

    /** 삭제되지 않은 반이고, 담당 선생님(관리자) 또는 수강 학생이면 통과 */
    public ClassroomInfo requireReadableClassroom(Long classroomId, AuthMember me) {
        ClassroomInfo classroom = classroom(classroomId);
        if (classroom.deleted()) {
            throw notFound();
        }
        if (owns(classroom.teacherId(), me) || (me.isStudent() && isEnrolled(classroomId, me.id()))) {
            return classroom;
        }
        throw notFound();
    }

    /** 담당 선생님(관리자)은 언제나, 수강 학생은 공개 시각 이후에만 */
    public HomeworkInfo requireReadableHomework(Long homeworkId, AuthMember me, LocalDateTime now) {
        HomeworkInfo homework = homework(homeworkId);
        if (homework.classroomDeleted()) {
            throw notFound();
        }
        if (owns(homework.teacherId(), me)) {
            return homework;
        }
        if (me.isStudent() && isEnrolled(homework.classroomId(), me.id()) && homework.isPublished(now)) {
            return homework;
        }
        throw notFound();
    }

    /** 학생 본인 제출 조회용 */
    public HomeworkInfo requireStudentHomework(Long homeworkId, AuthMember me, LocalDateTime now) {
        if (!me.isStudent()) {
            throw notFound();
        }
        return requireReadableHomework(homeworkId, me, now);
    }

    private ClassroomInfo classroom(Long classroomId) {
        ClassroomInfo info = caches.classroomInfo().get(classroomId, id -> readTx.run(() ->
                classroomRepository.findWithTeacherById(id).map(ClassroomInfo::from).orElse(null)));
        if (info == null) {
            throw notFound();
        }
        return info;
    }

    private HomeworkInfo homework(Long homeworkId) {
        HomeworkInfo info = caches.homeworkInfo().get(homeworkId, id -> readTx.run(() ->
                homeworkRepository.findWithClassroomById(id).map(HomeworkInfo::from).orElse(null)));
        if (info == null) {
            throw notFound();
        }
        return info;
    }

    private static boolean owns(Long teacherId, AuthMember me) {
        return me.isAdmin() || (me.isTeacher() && teacherId.equals(me.id()));
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND);
    }
}
