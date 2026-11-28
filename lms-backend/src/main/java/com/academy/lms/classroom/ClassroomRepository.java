package com.academy.lms.classroom;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 목록 조회는 모두 삭제된 반(deleted_at 있음)을 뺀다 */
public interface ClassroomRepository extends JpaRepository<Classroom, Long> {

    @Query("select c from Classroom c join fetch c.teacher where c.id = :id")
    Optional<Classroom> findWithTeacherById(@Param("id") Long id);

    @Query("""
            select c from Classroom c join fetch c.teacher
            where c.teacher.id = :teacherId and c.deletedAt is null
            order by c.createdAt desc
            """)
    List<Classroom> findByTeacherId(@Param("teacherId") Long teacherId);

    @Query("""
            select c from Classroom c join fetch c.teacher
            where c.deletedAt is null
              and c.id in (select e.classroom.id from Enrollment e where e.student.id = :studentId)
            order by c.createdAt desc
            """)
    List<Classroom> findEnrolledBy(@Param("studentId") Long studentId);

    @Query("select c from Classroom c join fetch c.teacher where c.deletedAt is null order by c.createdAt desc")
    List<Classroom> findAllWithTeacher();

    /** 회원가입 화면용. 로그인 전에도 보이므로 반 이름과 담당 선생님 이름만 내보낸다 */
    @Query("""
            select new com.academy.lms.classroom.PublicClassroom(c.id, c.name, t.name)
            from Classroom c join c.teacher t
            where c.deletedAt is null
            order by c.name
            """)
    List<PublicClassroom> findPublicList();
}
