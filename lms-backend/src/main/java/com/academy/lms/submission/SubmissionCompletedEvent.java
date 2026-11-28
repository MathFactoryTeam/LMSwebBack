package com.academy.lms.submission;

import com.academy.lms.homework.SubmissionType;

/**
 * 제출 완료 이벤트. 지금은 쓰는 곳이 없고, OMR 확장 때
 * "OMR 숙제면 SQS에 채점 작업을 넣는" 리스너가 이 이벤트를 받는다.
 */
public record SubmissionCompletedEvent(Long submissionId, Long homeworkId, SubmissionType submissionType) {
}
