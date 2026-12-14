package com.academy.lms.lecture;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.access.ReadAccess;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.lecture.LectureDtos.LectureRequest;
import com.academy.lms.lecture.LectureDtos.LectureView;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보기: 담당 선생님(관리자)과 그 반 학생. 올리기, 고치기, 지우기: 담당 선생님(관리자).
 * 권한이 없으면 대상이 있는지조차 알 수 없게 404 를 돌려준다.
 */
@Service
public class LectureService {

    private final LectureRepository lectureRepository;
    private final AccessGuard guard;
    private final ReadAccess readAccess;
    private final ReadTx readTx;

    public LectureService(LectureRepository lectureRepository, AccessGuard guard, ReadAccess readAccess,
                          ReadTx readTx) {
        this.lectureRepository = lectureRepository;
        this.guard = guard;
        this.readAccess = readAccess;
        this.readTx = readTx;
    }

    @Transactional
    public LectureView create(Long classroomId, LectureRequest request, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        String videoId = YouTubeUrls.videoId(request.url());
        Lecture lecture = lectureRepository.saveAndFlush(
                new Lecture(classroom, request.title().strip(), videoId, description(request)));
        return LectureView.from(lecture);
    }

    /** 권한 검사는 캐시로 하고, 목록을 읽을 때만 짧은 읽기 트랜잭션을 연다 */
    public List<LectureView> list(Long classroomId, AuthMember me) {
        readAccess.requireReadableClassroom(classroomId, me);
        return readTx.run(() -> lectureRepository.findWithClassroomByClassroomId(classroomId).stream()
                .map(LectureView::from)
                .toList());
    }

    public LectureView get(Long lectureId, AuthMember me) {
        LectureView lecture = readTx.run(() -> lectureRepository.findWithClassroomById(lectureId)
                .map(LectureView::from)
                .orElse(null));
        if (lecture == null) {
            throw notFound();
        }
        readAccess.requireReadableClassroom(lecture.classroomId(), me);
        return lecture;
    }

    @Transactional
    public LectureView update(Long lectureId, LectureRequest request, AuthMember me) {
        Lecture lecture = ownedLecture(lectureId, me);
        lecture.update(request.title().strip(), YouTubeUrls.videoId(request.url()), description(request));
        return LectureView.from(lectureRepository.saveAndFlush(lecture));
    }

    @Transactional
    public void delete(Long lectureId, AuthMember me) {
        lectureRepository.delete(ownedLecture(lectureId, me));
    }

    private Lecture ownedLecture(Long lectureId, AuthMember me) {
        Lecture lecture = lectureRepository.findWithClassroomById(lectureId).orElseThrow(LectureService::notFound);
        guard.ownedClassroom(lecture.getClassroom().getId(), me);
        return lecture;
    }

    /** 빈 설명은 저장하지 않는다 */
    private static String description(LectureRequest request) {
        String description = request.description();
        return description == null || description.isBlank() ? null : description.strip();
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND);
    }
}
