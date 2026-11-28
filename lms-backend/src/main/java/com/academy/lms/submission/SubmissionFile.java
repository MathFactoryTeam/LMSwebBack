package com.academy.lms.submission;

import com.academy.lms.global.common.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "submission_file")
public class SubmissionFile extends CreatedAtEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "file_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @Column(name = "s3_key", nullable = false, length = 300, unique = true)
    private String s3Key;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FileStatus status;

    @Column(name = "uploaded_at")
    private LocalDateTime uploadedAt;

    protected SubmissionFile() {
    }

    private SubmissionFile(Submission submission, String s3Key, String contentType) {
        this.submission = submission;
        this.s3Key = s3Key;
        this.contentType = contentType;
        this.status = FileStatus.PENDING;
    }

    public static SubmissionFile pending(Submission submission, String s3Key, String contentType) {
        return new SubmissionFile(submission, s3Key, contentType);
    }

    public void markUploaded(long sizeBytes, LocalDateTime now) {
        this.sizeBytes = sizeBytes;
        this.status = FileStatus.UPLOADED;
        this.uploadedAt = now;
    }

    public boolean isUploaded() {
        return status == FileStatus.UPLOADED;
    }

    public Long getId() {
        return id;
    }

    public Submission getSubmission() {
        return submission;
    }

    public String getS3Key() {
        return s3Key;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public FileStatus getStatus() {
        return status;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }
}
