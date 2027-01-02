package com.academy.lms.question;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    /** 숙제가 없는 질문도 나와야 하므로 homework 는 left join */
    String SUMMARY = """
            select new com.academy.lms.question.QuestionSummary(
                q.id, q.title, q.category, q.status, s.id, s.name, h.id, l.id, q.videoSeconds, q.createdAt,
                (select count(a) from Answer a where a.question = q and a.seenTracked = 1 and a.seenAt is null))
            from Question q join q.student s left join q.homework h left join q.lecture l
            """;

    @Query("""
            select q from Question q
            join fetch q.classroom c
            join fetch q.student
            left join fetch q.homework
            left join fetch q.lecture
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

    /** 강의 화면의 질문 목록: 영상 시점 순서, 시점 없는 질문은 뒤에 (최근 것부터) */
    String BY_LECTURE_ORDER =
            " order by case when q.videoSeconds is null then 1 else 0 end, q.videoSeconds, q.createdAt desc";

    @Query(SUMMARY + " where l.id = :lectureId" + BY_LECTURE_ORDER)
    List<QuestionSummary> findSummariesByLecture(@Param("lectureId") Long lectureId, Pageable pageable);

    @Query(SUMMARY + " where l.id = :lectureId and s.id = :studentId" + BY_LECTURE_ORDER)
    List<QuestionSummary> findSummariesByLectureAndStudent(@Param("lectureId") Long lectureId,
                                                           @Param("studentId") Long studentId, Pageable pageable);

    /** 강의를 지울 때: 질문은 남기고 어느 강의였는지만 지운다 */
    @Modifying
    @Query("update Question q set q.lecture = null, q.videoSeconds = null where q.lecture.id = :lectureId")
    int detachLecture(@Param("lectureId") Long lectureId);
}
