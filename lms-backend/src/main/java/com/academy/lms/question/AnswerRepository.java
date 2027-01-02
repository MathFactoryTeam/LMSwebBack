package com.academy.lms.question;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

    @Query("select a from Answer a join fetch a.teacher where a.question.id = :questionId order by a.createdAt asc")
    List<Answer> findWithTeacherByQuestionId(@Param("questionId") Long questionId);

    /** 처음 확인한 시각만 남긴다. 이미 확인한 답변은 바꾸지 않는다 */
    @Modifying
    @Query("""
            update Answer a set a.seenAt = :now
            where a.question.id = :questionId and a.id <= :lastAnswerId and a.seenAt is null
            """)
    int markSeen(@Param("questionId") Long questionId, @Param("lastAnswerId") Long lastAnswerId,
                 @Param("now") LocalDateTime now);
}
