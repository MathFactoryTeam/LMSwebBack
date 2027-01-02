package com.academy.lms.question;

import java.time.LocalDateTime;

/** 목록 조회용. 본문(CLOB)을 빼고 가져온다. unseenAnswerCount: 학생이 아직 확인하지 않은 답변 수 */
public record QuestionSummary(
        Long id,
        String title,
        QuestionCategory category,
        QuestionStatus status,
        Long studentId,
        String studentName,
        Long homeworkId,
        Long lectureId,
        Integer videoSeconds,
        LocalDateTime createdAt,
        Long unseenAnswerCount) {
}
