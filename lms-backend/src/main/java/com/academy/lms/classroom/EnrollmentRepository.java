package com.academy.lms.classroom;

import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    /** 권한 검사에서 가장 자주 불리는 쿼리. ux_enrollment 인덱스를 탄다. */
    boolean existsByClassroomIdAndStudentId(Long classroomId, Long studentId);

    @Query("select e.student.id from Enrollment e where e.classroom.id = :classroomId")
    Set<Long> findStudentIds(@Param("classroomId") Long classroomId);

    /** 선생님 전용 학생 화면의 권한 검사: 이 선생님의 (삭제되지 않은) 반 중 학생이 들어 있는 반 이름 */
    @Query("""
            select c.name from Enrollment e join e.classroom c
            where e.student.id = :studentId and c.teacher.id = :teacherId and c.deletedAt is null
            order by c.name""")
    List<String> findClassroomNamesTaughtBy(@Param("studentId") Long studentId, @Param("teacherId") Long teacherId);

    @Query("select e from Enrollment e join fetch e.student s where e.classroom.id = :classroomId order by s.name")
    List<Enrollment> findWithStudentByClassroomId(@Param("classroomId") Long classroomId);
}
