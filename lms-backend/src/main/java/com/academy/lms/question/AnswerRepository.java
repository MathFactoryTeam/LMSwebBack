package com.academy.lms.question;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

    @Query("select a from Answer a join fetch a.teacher where a.question.id = :questionId order by a.createdAt asc")
    List<Answer> findWithTeacherByQuestionId(@Param("questionId") Long questionId);
}
