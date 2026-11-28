package com.academy.lms.submission;

import com.academy.lms.global.config.AppProperties;
import com.academy.lms.storage.FileStorage;
import com.academy.lms.submission.SubmissionDtos.FeedbackView;
import com.academy.lms.submission.SubmissionDtos.FileView;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import java.util.List;
import org.springframework.stereotype.Component;

/** 제출 상세 응답을 만든다. 사진마다 5분짜리 조회 URL을 붙인다 */
@Component
public class SubmissionViewAssembler {

    private final SubmissionFileRepository fileRepository;
    private final FeedbackRepository feedbackRepository;
    private final FileStorage storage;
    private final AppProperties.Storage properties;

    public SubmissionViewAssembler(SubmissionFileRepository fileRepository, FeedbackRepository feedbackRepository,
                                   FileStorage storage, AppProperties.Storage properties) {
        this.fileRepository = fileRepository;
        this.feedbackRepository = feedbackRepository;
        this.storage = storage;
        this.properties = properties;
    }

    public SubmissionView assemble(Submission submission, List<Long> rejectedFileIds) {
        List<FileView> files = fileRepository
                .findBySubmissionIdAndStatusOrderByIdAsc(submission.getId(), FileStatus.UPLOADED).stream()
                .map(f -> new FileView(f.getId(), storage.presignView(f.getS3Key(), properties.viewUrlTtl()),
                        f.getContentType(), f.getSizeBytes()))
                .toList();
        FeedbackView feedback = feedbackRepository.findBySubmissionId(submission.getId())
                .map(f -> new FeedbackView(f.getTeacher().getName(), f.getContent(), f.getScore(), f.getUpdatedAt()))
                .orElse(null);
        return new SubmissionView(
                submission.getId(),
                submission.getHomework().getId(),
                submission.getStudent().getId(),
                submission.getStudent().getName(),
                submission.displayStatus(),
                submission.getSubmittedAt(),
                submission.isLate(),
                files,
                feedback,
                rejectedFileIds);
    }
}
