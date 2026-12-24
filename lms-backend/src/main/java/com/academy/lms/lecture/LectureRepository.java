package com.academy.lms.lecture;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 응답에 반 이름이 들어가므로 반을 함께 가져온다 */
public interface LectureRepository extends JpaRepository<Lecture, Long> {

    @Query("select l from Lecture l join fetch l.classroom where l.id = :id")
    Optional<Lecture> findWithClassroomById(@Param("id") Long id);

    /** 올린 순서대로 (1강, 2강, ...) */
    @Query("select l from Lecture l join fetch l.classroom c where c.id = :classroomId order by l.id asc")
    List<Lecture> findWithClassroomByClassroomId(@Param("classroomId") Long classroomId);

    /** 학생용: 반 전체 강의 + 이 학생을 골라 준 강의 */
    @Query("""
            select l from Lecture l join fetch l.classroom c
            where c.id = :classroomId and (l.targetAll = true or :studentId member of l.studentIds)
            order by l.id asc""")
    List<Lecture> findForStudent(@Param("classroomId") Long classroomId, @Param("studentId") Long studentId);
}
