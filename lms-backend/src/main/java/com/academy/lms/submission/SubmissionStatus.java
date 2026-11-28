package com.academy.lms.submission;

public enum SubmissionStatus {
    /** 업로드 URL을 받았지만 아직 제출 완료 전 */
    UPLOADING,
    /** 사진 확인이 끝나 선생님에게 보이는 상태 */
    SUBMITTED,
    /** 선생님이 피드백을 남김. 학생은 더 이상 수정할 수 없다. */
    REVIEWED,
    /** OMR 확장용 예약 값: 채점 중 */
    GRADING,
    /** OMR 확장용 예약 값: 자동 채점 완료 */
    GRADED
}
