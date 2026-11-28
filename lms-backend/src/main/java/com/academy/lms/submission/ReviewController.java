package com.academy.lms.submission;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.submission.SubmissionDtos.FeedbackRequest;
import com.academy.lms.submission.SubmissionDtos.FeedbackView;
import com.academy.lms.submission.SubmissionDtos.SubmissionRow;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/api/homeworks/{homeworkId}/submissions")
    public List<SubmissionRow> list(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId) {
        return reviewService.listForHomework(homeworkId, me);
    }

    @GetMapping("/api/submissions/{submissionId}")
    public SubmissionView detail(@AuthenticationPrincipal AuthMember me, @PathVariable Long submissionId) {
        return reviewService.detail(submissionId, me);
    }

    @PutMapping("/api/submissions/{submissionId}/feedback")
    public FeedbackView saveFeedback(@AuthenticationPrincipal AuthMember me, @PathVariable Long submissionId,
                                     @Valid @RequestBody FeedbackRequest request) {
        return reviewService.saveFeedback(submissionId, request, me);
    }
}
