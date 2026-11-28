package com.academy.lms.notification;

public enum NotificationType {
    /** 학생 제출 → 선생님 (사이트 + 10분 묶음 메일) */
    SUBMISSION_RECEIVED,
    /** 학생 질문 → 선생님 (사이트 + 즉시 메일) */
    QUESTION_CREATED,
    /** 선생님 피드백 → 학생 (사이트만) */
    FEEDBACK_CREATED,
    /** 선생님 답변 → 학생 (사이트만) */
    ANSWER_CREATED,
    /** 학생 가입 요청 → 반 담당 선생님 (사이트 + 10분 묶음 메일) */
    SIGNUP_REQUESTED
}
