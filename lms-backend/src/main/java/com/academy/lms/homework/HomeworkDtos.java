package com.academy.lms.homework;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class HomeworkDtos {

    private HomeworkDtos() {
    }

    public record HomeworkRequest(
            @NotBlank @Size(max = 200) String title,
            @Size(max = 20000) String description,
            SubmissionType submissionType,
            @NotNull @Min(1) @Max(10) Integer maxPhotos,
            @NotNull LocalDateTime publishAt,
            @NotNull LocalDateTime dueAt,
            Boolean allowLate) {
    }

    public record HomeworkDetail(
            Long id,
            Long classroomId,
            String title,
            String description,
            SubmissionType submissionType,
            int maxPhotos,
            LocalDateTime publishAt,
            LocalDateTime dueAt,
            boolean allowLate) {

        public static HomeworkDetail from(Homework homework) {
            return new HomeworkDetail(homework.getId(), homework.getClassroom().getId(), homework.getTitle(),
                    homework.getDescription(), homework.getSubmissionType(), homework.getMaxPhotos(),
                    homework.getPublishAt(), homework.getDueAt(), homework.isAllowLate());
        }
    }

    /** 학생 대시보드 카드: 숙제 + 내 제출 상태 (NOT_SUBMITTED, UPLOADING, SUBMITTED, REVIEWED) */
    public record UpcomingHomework(HomeworkSummary homework, String myStatus) {
    }
}
