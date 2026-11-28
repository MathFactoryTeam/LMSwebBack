package com.academy.lms.submission;

import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.access.ReadAccess;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.config.AppProperties;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.Homework;
import com.academy.lms.homework.SubmissionType;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.notification.NotificationType;
import com.academy.lms.notification.TargetType;
import com.academy.lms.storage.FileStorage;
import com.academy.lms.storage.PresignedUpload;
import com.academy.lms.storage.StoredObject;
import com.academy.lms.submission.SubmissionDtos.FileSpec;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import com.academy.lms.submission.SubmissionDtos.UploadTarget;
import com.academy.lms.submission.SubmissionDtos.UploadUrlsRequest;
import com.academy.lms.submission.SubmissionDtos.UploadUrlsResponse;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 학생의 사진 숙제 제출.
 * 사진은 브라우저가 S3에 직접 올리고, 이 서비스는 업로드 권한 발급과 업로드 확인만 한다.
 */
@Service
@Transactional
public class SubmissionService {

    private final AccessGuard guard;
    private final SubmissionRepository submissionRepository;
    private final SubmissionFileRepository fileRepository;
    private final MemberRepository memberRepository;
    private final FileStorage storage;
    private final AppProperties.Storage properties;
    private final SubmissionViewAssembler assembler;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher events;
    private final ReadAccess readAccess;
    private final HotCaches caches;
    private final ReadTx readTx;
    private final Clock clock;

    public SubmissionService(AccessGuard guard, SubmissionRepository submissionRepository,
                             SubmissionFileRepository fileRepository, MemberRepository memberRepository,
                             FileStorage storage, AppProperties.Storage properties,
                             SubmissionViewAssembler assembler, NotificationService notificationService,
                             ApplicationEventPublisher events, ReadAccess readAccess, HotCaches caches,
                             ReadTx readTx, Clock clock) {
        this.guard = guard;
        this.submissionRepository = submissionRepository;
        this.fileRepository = fileRepository;
        this.memberRepository = memberRepository;
        this.storage = storage;
        this.properties = properties;
        this.assembler = assembler;
        this.notificationService = notificationService;
        this.events = events;
        this.readAccess = readAccess;
        this.caches = caches;
        this.readTx = readTx;
        this.clock = clock;
    }

    /** 1~2단계: 권한 확인 후 SUBMISSION(UPLOADING)과 SUBMISSION_FILE(PENDING)을 만들고 업로드 URL을 준다 */
    public UploadUrlsResponse issueUploadUrls(Long homeworkId, UploadUrlsRequest request, AuthMember me) {
        LocalDateTime now = now();
        Homework homework = guard.studentHomework(homeworkId, me, now);
        ensurePhotoHomework(homework);
        if (!homework.acceptsSubmissionAt(now)) {
            throw new BusinessException(ErrorCode.SUBMISSION_CLOSED);
        }
        List<String> contentTypes = request.files().stream().map(this::validateSpec).toList();

        Submission submission = submissionRepository.findByHomeworkIdAndStudentId(homeworkId, me.id())
                .orElseGet(() -> submissionRepository.save(
                        Submission.start(homework, memberRepository.getReferenceById(me.id()))));
        if (submission.isReviewed()) {
            throw new BusinessException(ErrorCode.SUBMISSION_REVIEWED);
        }

        // 이전에 URL만 받고 끝내지 않은 업로드는 버린다 (한 번에 모든 URL을 받아 가는 흐름이므로)
        List<SubmissionFile> stale = fileRepository
                .findBySubmissionIdAndStatusOrderByIdAsc(submission.getId(), FileStatus.PENDING);
        stale.forEach(file -> storage.delete(file.getS3Key()));
        fileRepository.deleteAll(stale);

        long uploaded = fileRepository.countBySubmissionIdAndStatus(submission.getId(), FileStatus.UPLOADED);
        if (uploaded + contentTypes.size() > homework.getMaxPhotos()) {
            throw new BusinessException(ErrorCode.TOO_MANY_PHOTOS);
        }

        List<UploadTarget> targets = new ArrayList<>();
        for (String contentType : contentTypes) {
            String key = "submissions/%d/%d/%s.%s".formatted(homeworkId, me.id(), UUID.randomUUID(),
                    extensionOf(contentType));
            SubmissionFile file = fileRepository.save(SubmissionFile.pending(submission, key, contentType));
            PresignedUpload upload = storage.presignUpload(key, contentType, properties.uploadUrlTtl());
            targets.add(new UploadTarget(file.getId(), upload.url(), upload.method(), upload.headers(),
                    upload.expiresAt()));
        }
        caches.onSubmissionChanged(homeworkId, me.id());
        return new UploadUrlsResponse(submission.getId(), targets);
    }

    /**
     * 4~6단계: S3에 사진이 실제로 있는지, 크기와 형식이 맞는지 확인하고 제출을 완료한다.
     * 선생님 알림은 같은 트랜잭션에서 만든다.
     */
    public SubmissionView complete(Long homeworkId, AuthMember me) {
        LocalDateTime now = now();
        Homework homework = guard.studentHomework(homeworkId, me, now);
        if (!homework.acceptsSubmissionAt(now)) {
            throw new BusinessException(ErrorCode.SUBMISSION_CLOSED);
        }
        Submission submission = submissionRepository.findByHomeworkIdAndStudentId(homeworkId, me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NO_FILES));
        if (submission.isReviewed()) {
            throw new BusinessException(ErrorCode.SUBMISSION_REVIEWED);
        }

        List<SubmissionFile> pending = fileRepository
                .findBySubmissionIdAndStatusOrderByIdAsc(submission.getId(), FileStatus.PENDING);
        long alreadyUploaded = fileRepository.countBySubmissionIdAndStatus(submission.getId(), FileStatus.UPLOADED);

        // 먼저 모두 확인만 한다. 하나라도 아직 안 올라왔으면 아무것도 바꾸지 않고 거절한다
        Map<SubmissionFile, StoredObject> found = new LinkedHashMap<>();
        for (SubmissionFile file : pending) {
            StoredObject object = storage.head(file.getS3Key())
                    .orElseThrow(() -> new BusinessException(ErrorCode.FILE_NOT_UPLOADED));
            found.put(file, object);
        }

        List<Long> rejected = new ArrayList<>();
        int accepted = 0;
        for (Map.Entry<SubmissionFile, StoredObject> entry : found.entrySet()) {
            SubmissionFile file = entry.getKey();
            StoredObject object = entry.getValue();
            boolean tooLarge = object.sizeBytes() > properties.maxFileSizeBytes();
            boolean typeChanged = !file.getContentType().equals(normalize(object.contentType()));
            if (tooLarge || typeChanged) {
                storage.delete(file.getS3Key());
                fileRepository.delete(file);
                rejected.add(file.getId());
            } else {
                file.markUploaded(object.sizeBytes(), now);
                accepted++;
            }
        }

        if (alreadyUploaded + accepted == 0) {
            throw new BusinessException(rejected.isEmpty() ? ErrorCode.NO_FILES : ErrorCode.FILE_TOO_LARGE);
        }
        if (accepted > 0 || !submission.isVisibleToTeacher()) {
            submission.submit(now, homework.isLateAt(now));
            notifyTeacher(homework, submission, me);
            events.publishEvent(new SubmissionCompletedEvent(submission.getId(), homework.getId(),
                    homework.getSubmissionType()));
        }
        caches.onSubmissionChanged(homeworkId, me.id());
        return assembler.assemble(submission, rejected);
    }

    /** 학생이 숙제 화면을 새로고침할 때마다 부른다. 캐시를 먼저 보고, 없을 때만 DB를 읽는다 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Optional<SubmissionView> mySubmission(Long homeworkId, AuthMember me) {
        readAccess.requireStudentHomework(homeworkId, me, now());
        return caches.mySubmission().get(HotCaches.key(homeworkId, me.id()), k -> readTx.run(() ->
                submissionRepository.findByHomeworkIdAndStudentId(homeworkId, me.id())
                        .map(submission -> assembler.assemble(submission, List.of()))));
    }

    /** 마감 전, 피드백 전이면 올린 사진을 지울 수 있다 */
    public void deleteFile(Long homeworkId, Long fileId, AuthMember me) {
        LocalDateTime now = now();
        Homework homework = guard.studentHomework(homeworkId, me, now);
        if (!homework.acceptsSubmissionAt(now)) {
            throw new BusinessException(ErrorCode.SUBMISSION_CLOSED);
        }
        Submission submission = submissionRepository.findByHomeworkIdAndStudentId(homeworkId, me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (submission.isReviewed()) {
            throw new BusinessException(ErrorCode.SUBMISSION_REVIEWED);
        }
        SubmissionFile file = fileRepository.findByIdAndSubmissionId(fileId, submission.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        storage.delete(file.getS3Key());
        fileRepository.delete(file);
        fileRepository.flush();
        if (fileRepository.countBySubmissionIdAndStatus(submission.getId(), FileStatus.UPLOADED) == 0) {
            submission.revertToUploading();
        }
        caches.onSubmissionChanged(homeworkId, me.id());
    }

    private void notifyTeacher(Homework homework, Submission submission, AuthMember me) {
        Long teacherId = homework.getClassroom().getTeacher().getId();
        String studentName = memberRepository.findById(me.id()).map(Member::getName).orElse("학생");
        String message = "%s 학생이 '%s' 숙제를 제출했습니다.%s".formatted(studentName, homework.getTitle(),
                submission.isLate() ? " (지각)" : "");
        notificationService.notify(teacherId, NotificationType.SUBMISSION_RECEIVED, TargetType.SUBMISSION,
                submission.getId(), message, EmailPolicy.DIGEST);
    }

    private String validateSpec(FileSpec spec) {
        String contentType = normalize(spec.contentType());
        if (!properties.allowedContentTypes().contains(contentType)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }
        if (spec.sizeBytes() > properties.maxFileSizeBytes()) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        return contentType;
    }

    private void ensurePhotoHomework(Homework homework) {
        if (homework.getSubmissionType() != SubmissionType.PHOTO) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_SUBMISSION_TYPE);
        }
    }

    private static String normalize(String contentType) {
        if (contentType == null) {
            return "";
        }
        int semicolon = contentType.indexOf(';');
        String base = semicolon >= 0 ? contentType.substring(0, semicolon) : contentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private static String extensionOf(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "image/heic" -> "heic";
            default -> "bin";
        };
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
