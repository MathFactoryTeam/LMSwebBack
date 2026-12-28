package com.academy.lms.lecture;

import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.lecture.LectureDtos.LectureView;
import com.academy.lms.lecture.LectureDtos.WatchEvent;
import com.academy.lms.lecture.LectureDtos.WatchRequest;
import com.academy.lms.lecture.LectureDtos.WatchRow;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 강의 재생, 화면 이탈, 머문 시간 기록. 학생 브라우저가 알려 주는 값이라 참고용이다 */
@Service
public class LectureWatchService {

    private final LectureService lectureService;
    private final LectureWatchRepository watchRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final ReadTx readTx;
    private final TransactionTemplate tx;
    private final Clock clock;

    public LectureWatchService(LectureService lectureService, LectureWatchRepository watchRepository,
                               EnrollmentRepository enrollmentRepository, ReadTx readTx,
                               PlatformTransactionManager transactionManager, Clock clock) {
        this.lectureService = lectureService;
        this.watchRepository = watchRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.readTx = readTx;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public void record(Long lectureId, WatchRequest request, AuthMember me) {
        if (!me.isStudent()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (request.event() == WatchEvent.STAY && request.seconds() == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        lectureService.get(lectureId, me);
        try {
            tx.executeWithoutResult(status -> save(lectureId, me.id(), request));
        } catch (DataIntegrityViolationException e) {
            // 첫 기록 두 개가 동시에 들어온 경우: 이제 줄이 있으므로 다시 하면 갱신된다
            tx.executeWithoutResult(status -> save(lectureId, me.id(), request));
        }
    }

    /** 담당 선생님만 (학생도 관리자도 볼 수 없다): 이 강의를 볼 학생 전체 (아직 재생하지 않은 학생도 나온다) */
    public List<WatchRow> list(Long lectureId, AuthMember me) {
        if (!me.isTeacher()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        LectureView lecture = lectureService.get(lectureId, me);
        return readTx.run(() -> {
            Map<Long, LectureWatch> watches = watchRepository.findByLectureId(lectureId).stream()
                    .collect(Collectors.toMap(LectureWatch::getStudentId, Function.identity()));
            return enrollmentRepository.findWithStudentByClassroomId(lecture.classroomId()).stream()
                    .map(e -> e.getStudent())
                    .filter(s -> lecture.targetAll() || lecture.studentIds().contains(s.getId()))
                    .map(s -> {
                        LectureWatch w = watches.get(s.getId());
                        return w == null
                                ? new WatchRow(s.getId(), s.getName(), 0, 0, null, null)
                                : new WatchRow(s.getId(), s.getName(), w.getLeaveCount(), w.getStaySeconds(),
                                        w.getLastPlayedAt(), w.getLastLeftAt());
                    })
                    .toList();
        });
    }

    private void save(Long lectureId, Long studentId, WatchRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);
        LectureWatch watch = watchRepository.findForUpdate(lectureId, studentId)
                .orElseGet(() -> new LectureWatch(lectureId, studentId));
        switch (request.event()) {
            case PLAY -> watch.play(now);
            case LEAVE -> watch.leave(now);
            case STAY -> watch.stay(request.seconds(), now);
        }
        watchRepository.saveAndFlush(watch);
    }
}
