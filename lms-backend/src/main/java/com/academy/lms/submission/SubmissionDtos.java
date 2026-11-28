package com.academy.lms.submission;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class SubmissionDtos {

    private SubmissionDtos() {
    }

    /** 브라우저가 올리려는 사진 정보. 크기는 자기 신고값이라 제출 완료 때 S3에서 다시 확인한다 */
    public record FileSpec(@NotBlank String contentType, @NotNull @Positive Long sizeBytes) {
    }

    public record UploadUrlsRequest(@NotEmpty @Size(max = 10) List<@Valid FileSpec> files) {
    }

    public record UploadTarget(Long fileId, String uploadUrl, String method, Map<String, String> headers,
                               Instant expiresAt) {
    }

    public record UploadUrlsResponse(Long submissionId, List<UploadTarget> uploads) {
    }

    public record FileView(Long fileId, String viewUrl, String contentType, Long sizeBytes) {
    }

    public record FeedbackView(String teacherName, String content, BigDecimal score, LocalDateTime updatedAt) {
    }

    /**
     * 제출 상세. rejectedFileIds 는 제출 완료 시 크기나 형식이 맞지 않아 지운 사진이다.
     */
    public record SubmissionView(
            Long submissionId,
            Long homeworkId,
            Long studentId,
            String studentName,
            String status,
            LocalDateTime submittedAt,
            boolean late,
            List<FileView> files,
            FeedbackView feedback,
            List<Long> rejectedFileIds) {
    }

    /** 선생님용 제출 현황 한 줄. 미제출 학생도 포함한다 */
    public record SubmissionRow(
            Long studentId,
            String studentName,
            Long submissionId,
            String status,
            LocalDateTime submittedAt,
            boolean late,
            long photoCount,
            BigDecimal score) {
    }

    public record FeedbackRequest(
            @NotBlank @Size(max = 5000) String content,
            @DecimalMin("0") @DecimalMax("1000") BigDecimal score) {
    }
}
