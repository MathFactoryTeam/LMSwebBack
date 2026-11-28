package com.academy.lms.submission;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import com.academy.lms.submission.SubmissionDtos.UploadUrlsRequest;
import com.academy.lms.submission.SubmissionDtos.UploadUrlsResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 학생 본인의 제출. 경로에 학생 ID가 없으므로 남의 제출을 가리킬 방법이 없다 */
@RestController
@RequestMapping("/api/homeworks/{homeworkId}/submission")
public class SubmissionController {

    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping("/upload-urls")
    public UploadUrlsResponse uploadUrls(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId,
                                         @Valid @RequestBody UploadUrlsRequest request) {
        return submissionService.issueUploadUrls(homeworkId, request, me);
    }

    @PostMapping("/complete")
    public SubmissionView complete(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId) {
        return submissionService.complete(homeworkId, me);
    }

    @GetMapping
    public ResponseEntity<SubmissionView> mySubmission(@AuthenticationPrincipal AuthMember me,
                                                       @PathVariable Long homeworkId) {
        return submissionService.mySubmission(homeworkId, me)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @DeleteMapping("/files/{fileId}")
    public ResponseEntity<Void> deleteFile(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId,
                                           @PathVariable Long fileId) {
        submissionService.deleteFile(homeworkId, fileId, me);
        return ResponseEntity.noContent().build();
    }
}
