package com.academy.lms.lecture;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.access.ReadAccess;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.lecture.LectureDtos.ChapterDto;
import com.academy.lms.lecture.LectureDtos.LectureRequest;
import com.academy.lms.lecture.LectureDtos.LectureView;
import com.academy.lms.question.QuestionRepository;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보기: 담당 선생님(관리자)과 그 반 학생 중 강의 대상인 학생. 올리기, 고치기, 지우기: 담당 선생님(관리자).
 * 권한이 없으면 대상이 있는지조차 알 수 없게 404 를 돌려준다.
 */
@Service
public class LectureService {

    private final LectureRepository lectureRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuestionRepository questionRepository;
    private final LectureWatchRepository watchRepository;
    private final AccessGuard guard;
    private final ReadAccess readAccess;
    private final ReadTx readTx;

    public LectureService(LectureRepository lectureRepository, EnrollmentRepository enrollmentRepository,
                          QuestionRepository questionRepository, LectureWatchRepository watchRepository,
                          AccessGuard guard, ReadAccess readAccess, ReadTx readTx) {
        this.lectureRepository = lectureRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.questionRepository = questionRepository;
        this.watchRepository = watchRepository;
        this.guard = guard;
        this.readAccess = readAccess;
        this.readTx = readTx;
    }

    @Transactional
    public LectureView create(Long classroomId, LectureRequest request, AuthMember me) {
        Classroom classroom = guard.ownedClassroom(classroomId, me);
        String videoId = YouTubeUrls.videoId(request.url());
        Lecture lecture = new Lecture(classroom, request.title().strip(), videoId, description(request));
        applyAudienceAndChapters(lecture, classroomId, request);
        return LectureView.from(lectureRepository.saveAndFlush(lecture), true);
    }

    /** 권한 검사는 캐시로 하고, 목록을 읽을 때만 짧은 읽기 트랜잭션을 연다. 학생에게는 자기가 볼 강의만 */
    public List<LectureView> list(Long classroomId, AuthMember me) {
        readAccess.requireReadableClassroom(classroomId, me);
        boolean teacher = !me.isStudent();
        return readTx.run(() -> (teacher
                ? lectureRepository.findWithClassroomByClassroomId(classroomId)
                : lectureRepository.findForStudent(classroomId, me.id())).stream()
                .map(l -> LectureView.from(l, teacher))
                .toList());
    }

    public LectureView get(Long lectureId, AuthMember me) {
        boolean teacher = !me.isStudent();
        Visible found = readTx.run(() -> lectureRepository.findWithClassroomById(lectureId)
                .map(l -> new Visible(LectureView.from(l, teacher), teacher || l.isFor(me.id())))
                .orElse(null));
        if (found == null) {
            throw notFound();
        }
        readAccess.requireReadableClassroom(found.view().classroomId(), me);
        if (!found.visible()) {
            throw notFound();
        }
        return found.view();
    }

    @Transactional
    public LectureView update(Long lectureId, LectureRequest request, AuthMember me) {
        Lecture lecture = ownedLecture(lectureId, me);
        lecture.update(request.title().strip(), YouTubeUrls.videoId(request.url()), description(request));
        applyAudienceAndChapters(lecture, lecture.getClassroom().getId(), request);
        return LectureView.from(lectureRepository.saveAndFlush(lecture), true);
    }

    /** 강의를 지워도 학생 질문은 남긴다 (어느 강의였는지만 지운다) */
    @Transactional
    public void delete(Long lectureId, AuthMember me) {
        Lecture lecture = ownedLecture(lectureId, me);
        questionRepository.detachLecture(lectureId);
        watchRepository.deleteByLecture(lectureId);
        lectureRepository.delete(lecture);
    }

    private void applyAudienceAndChapters(Lecture lecture, Long classroomId, LectureRequest request) {
        boolean all = request.targetAll() == null || request.targetAll();
        Set<Long> students = new LinkedHashSet<>();
        if (!all) {
            if (request.studentIds() != null) {
                request.studentIds().stream().filter(Objects::nonNull).forEach(students::add);
            }
            if (students.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "강의를 볼 학생을 한 명 이상 고르세요.");
            }
            if (!enrollmentRepository.findStudentIds(classroomId).containsAll(students)) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "이 반 학생이 아닌 학생이 들어 있어요.");
            }
        }
        lecture.changeAudience(all, students);

        List<ChapterDto> chapters = request.chapters() == null ? List.of() : request.chapters();
        lecture.changeChapters(chapters.stream()
                .sorted(Comparator.comparing(ChapterDto::seconds))
                .map(c -> new LectureChapter(c.seconds(), c.title().strip()))
                .toList());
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

    private record Visible(LectureView view, boolean visible) {
    }
}
