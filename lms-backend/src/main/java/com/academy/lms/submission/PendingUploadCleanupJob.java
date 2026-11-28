package com.academy.lms.submission;

import com.academy.lms.global.config.AppProperties;
import com.academy.lms.storage.FileStorage;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * URL만 받고 제출을 끝내지 않은 사진(PENDING)을 1시간 뒤에 S3와 DB에서 지운다.
 * S3 삭제에 실패한 행은 남겨 두고 다음 실행 때 다시 시도한다.
 */
@Component
public class PendingUploadCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(PendingUploadCleanupJob.class);
    private static final int MAX_BATCHES_PER_RUN = 5;

    private final SubmissionFileRepository fileRepository;
    private final FileStorage storage;
    private final AppProperties.Storage properties;
    private final Clock clock;

    public PendingUploadCleanupJob(SubmissionFileRepository fileRepository, FileStorage storage,
                                   AppProperties.Storage properties, Clock clock) {
        this.fileRepository = fileRepository;
        this.storage = storage;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.storage.cleanup-interval:PT30M}", initialDelayString = "PT1M")
    public void run() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minus(properties.pendingTtl());
        int removed = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            List<SubmissionFile> stale = fileRepository
                    .findTop200ByStatusAndCreatedAtBeforeOrderByIdAsc(FileStatus.PENDING, cutoff);
            if (stale.isEmpty()) {
                break;
            }
            List<Long> deletable = new ArrayList<>();
            for (SubmissionFile file : stale) {
                try {
                    storage.delete(file.getS3Key());
                    deletable.add(file.getId());
                } catch (RuntimeException e) {
                    log.warn("PENDING 사진 삭제 실패, 다음 실행에서 다시 시도: {}", file.getS3Key(), e);
                }
            }
            if (deletable.isEmpty()) {
                break;
            }
            fileRepository.deleteAllByIdInBatch(deletable);
            removed += deletable.size();
            if (stale.size() < 200) {
                break;
            }
        }
        if (removed > 0) {
            log.info("버려진 업로드 {}건을 정리했습니다.", removed);
        }
    }
}
