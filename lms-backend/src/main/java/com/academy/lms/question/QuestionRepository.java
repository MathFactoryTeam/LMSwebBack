package com.academy.lms.question;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    /** 숙제가 없는 질문도 나와야 하므로 homework 는 left join */
    String SUMMARY = """
            select new com.academy.lms.question.QuestionSummary(
                q.id, q.title, q.status, s.id, s.name, h.id, q.createdAt)
            from Question q join q.student s left join q.homework h
            """;

    @Query("""
            select q from Question q
            join fetch q.classroom c
            join fetch q.student
            left join fetch q.homework
            where q.id = :id
            """)
    Optional<Question> findDetailById(@Param("id") Long id);

    @Query(value = SUMMARY + " where q.classroom.id = :classroomId order by q.createdAt desc",
            countQuery = "select count(q) from Question q where q.classroom.id = :classroomId")
    Page<QuestionSummary> findSummaries(@Param("classroomId") Long classroomId, Pageable pageable);

    @Query(value = SUMMARY + " where q.classroom.id = :classroomId and s.id = :studentId order by q.createdAt desc",
            countQuery = """
                    select count(q) from Question q
                    where q.classroom.id = :classroomId and q.student.id = :studentId
                    """)
    Page<QuestionSummary> findSummariesByStudent(@Param("classroomId") Long classroomId,
                                                 @Param("studentId") Long studentId,
                                                 Pageable pageable);
}
