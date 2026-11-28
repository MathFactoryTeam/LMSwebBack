package com.academy.lms.homework;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.access.ReadAccess;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.HomeworkDtos.HomeworkDetail;
import com.academy.lms.homework.HomeworkDtos.HomeworkRequest;
import com.academy.lms.homework.HomeworkDtos.UpcomingHomework;
import com.academy.lms.submission.Submission;
import com.academy.lms.submission.SubmissionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 쓰기(등록, 수정)는 트랜잭션 안에서 DB에 바로 반영하고, 커밋 뒤 캐시를 지운다.
 * 학생이 새로고침마다 부르는 조회(목록, 상세, 대시보드)는 캐시를 먼저 보고, 트랜잭션을 걸지 않는다.
 */
@Service
public class HomeworkService {

    private static final String NOT_SUBMITTED = "NOT_SUBMITTED";

    private final HomeworkRepository homeworkRepository;
    private final SubmissionRepository submissionRepository;
    private final AccessGuard guard;
    private final ReadAccess readAccess;
    private final HotCaches caches;
    private final ReadTx readTx;
    private final Clock clock;

    public HomeworkService(HomeworkRepository homeworkRepository, SubmissionRepository submissionRepository,
                           AccessGuard guard, ReadAccess readAccess, HotCaches caches, ReadTx readTx, Clock clock) {
        this.homeworkRepository = homeworkRepository;
        this.submissionRepository = submissionRepository;
        this.guard = guard;
        this.readAccess = readAccess;
        this.caches = caches;
        this.readTx = readTx;
        this.clock = clock;
    }

    @Transactional
    public HomeworkDetail create(Long classroomId, HomeworkRequest request, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        validate(request);
        Homework homework = homeworkRepository.save(new Homework(classroom, request.title(), request.description(),
                SubmissionType.PHOTO, request.maxPhotos(), request.publishAt(), request.dueAt(),
                Boolean.TRUE.equals(request.allowLate())));
        caches.onHomeworkChanged(classroomId, homework.getId());
        return HomeworkDetail.from(homework);
    }

    @Transactional
    public HomeworkDetail update(Long homeworkId, HomeworkRequest request, AuthMember me) {
        Homework homework = guard.ownedHomework(homeworkId, me);
        validate(request);
        homework.update(request.title(), request.description(), request.maxPhotos(), request.publishAt(),
                request.dueAt(), Boolean.TRUE.equals(request.allowLate()));
        caches.onHomeworkChanged(homework.getClassroom().getId(), homeworkId);
        return HomeworkDetail.from(homework);
    }

    /** 반 숙제 목록. 학생에게는 공개 시각이 지난 것만 (캐시된 전체 목록을 현재 시각으로 거른다) */
    public List<HomeworkSummary> list(Long classroomId, AuthMember me) {
        readAccess.requireReadableClassroom(classroomId, me);
        List<HomeworkSummary> all = caches.classroomHomeworks().get(classroomId,
                id -> readTx.run(() -> List.copyOf(homeworkRepository.findSummaries(id))));
        if (!me.isStudent()) {
            return all;
        }
        LocalDateTime now = now();
        return all.stream().filter(h -> !h.publishAt().isAfter(now)).toList();
    }

    public HomeworkDetail get(Long homeworkId, AuthMember me) {
        return readAccess.requireReadableHomework(homeworkId, me, now()).detail();
    }

    /** 학생 대시보드 카드: 마감 전 숙제와 내 제출 상태 (학생별 캐시) */
    public List<UpcomingHomework> upcoming(AuthMember me) {
        if (!me.isStudent()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return caches.upcoming().get(me.id(), studentId -> readTx.run(() -> loadUpcoming(studentId)));
    }

    private List<UpcomingHomework> loadUpcoming(Long studentId) {
        List<HomeworkSummary> homeworks = homeworkRepository.findUpcomingForStudent(studentId, now());
        if (homeworks.isEmpty()) {
            return List.of();
        }
        List<Long> ids = homeworks.stream().map(HomeworkSummary::id).toList();
        Map<Long, String> statusByHomework = submissionRepository.findByStudentIdAndHomeworkIdIn(studentId, ids)
                .stream()
                .collect(Collectors.toMap(s -> s.getHomework().getId(), Submission::displayStatus));
        return homeworks.stream()
                .map(h -> new UpcomingHomework(h, statusByHomework.getOrDefault(h.id(), NOT_SUBMITTED)))
                .toList();  // toList() 는 수정할 수 없는 목록이라 캐시에 그대로 둬도 안전하다
    }

    private void validate(HomeworkRequest request) {
        if (request.submissionType() == SubmissionType.OMR) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_SUBMISSION_TYPE);
        }
        if (!request.publishAt().isBefore(request.dueAt())) {
            throw new BusinessException(ErrorCode.INVALID_SCHEDULE);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
