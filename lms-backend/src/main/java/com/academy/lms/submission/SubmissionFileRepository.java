package com.academy.lms.submission;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubmissionFileRepository extends JpaRepository<SubmissionFile, Long> {

    List<SubmissionFile> findBySubmissionIdAndStatusOrderByIdAsc(Long submissionId, FileStatus status);

    long countBySubmissionIdAndStatus(Long submissionId, FileStatus status);

    Optional<SubmissionFile> findByIdAndSubmissionId(Long id, Long submissionId);

    /** 정리 스케줄러: 오래된 PENDING 파일. ix_file_status_created 인덱스를 탄다 */
    List<SubmissionFile> findTop200ByStatusAndCreatedAtBeforeOrderByIdAsc(FileStatus status, LocalDateTime cutoff);

    @Query("""
            select new com.academy.lms.submission.FileCount(f.submission.id, count(f))
            from SubmissionFile f
            where f.submission.id in :submissionIds and f.status = :status
            group by f.submission.id
            """)
    List<FileCount> countGroupedBySubmission(@Param("submissionIds") Collection<Long> submissionIds,
                                             @Param("status") FileStatus status);
}
