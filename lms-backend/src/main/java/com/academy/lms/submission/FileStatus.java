package com.academy.lms.submission;

public enum FileStatus {
    /** 업로드 URL만 발급된 상태. 1시간이 지나면 정리 대상 */
    PENDING,
    /** S3에 실제로 있는 것을 확인한 상태 */
    UPLOADED
}
