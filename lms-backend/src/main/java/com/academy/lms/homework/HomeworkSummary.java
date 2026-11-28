package com.academy.lms.homework;

import java.time.LocalDateTime;

/** 목록 조회용. 본문(CLOB)을 빼고 가져온다. */
public record HomeworkSummary(
        Long id,
        Long classroomId,
        String classroomName,
        String title,
        SubmissionType submissionType,
        Integer maxPhotos,
        LocalDateTime publishAt,
        LocalDateTime dueAt,
        Boolean allowLate) {
}
