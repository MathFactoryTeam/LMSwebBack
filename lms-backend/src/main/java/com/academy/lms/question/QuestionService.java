package com.academy.lms.question;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.common.PageResponse;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.Homework;
import com.academy.lms.homework.HomeworkRepository;
import com.academy.lms.lecture.Lecture;
import com.academy.lms.lecture.LectureDtos.LectureView;
import com.academy.lms.lecture.LectureRepository;
import com.academy.lms.lecture.LectureService;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.notification.NotificationType;
import com.academy.lms.notification.TargetType;
import com.academy.lms.question.QuestionDtos.AnswerRequest;
import com.academy.lms.question.QuestionDtos.AnswerView;
import com.academy.lms.question.QuestionDtos.AnswersSeenRequest;
import com.academy.lms.question.QuestionDtos.QuestionDetail;
import com.academy.lms.question.QuestionDtos.QuestionRequest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class QuestionService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int LECTURE_QUESTION_LIMIT = 300;

    private final AccessGuard guard;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final HomeworkRepository homeworkRepository;
    private final MemberRepository memberRepository;
    private final LectureService lectureService;
    private final LectureRepository lectureRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public QuestionService(AccessGuard guard, QuestionRepository questionRepository,
                           AnswerRepository answerRepository, HomeworkRepository homeworkRepository,
                           MemberRepository memberRepository, LectureService lectureService,
                           LectureRepository lectureRepository, NotificationService notificationService,
                           Clock clock) {
        this.guard = guard;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.homeworkRepository = homeworkRepository;
        this.memberRepository = memberRepository;
        this.lectureService = lectureService;
        this.lectureRepository = lectureRepository;
        this.notificationService = notificationService;
        this.clock = clock;
    }

    /** 학생이 질문을 올리면 선생님에게 사이트 알림과 즉시 메일이 간다 */
    public QuestionDetail create(Long classroomId, QuestionRequest request, AuthMember me) {
        if (!me.isStudent()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Classroom classroom = guard.accessibleClassroom(classroomId, me);
        Homework homework = resolveHomework(classroomId, request.homeworkId());
        Member student = memberRepository.findById(me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

        Lecture lecture = resolveLecture(classroomId, request, me);
        QuestionCategory category = resolveCategory(request);
        Integer videoSeconds = lecture == null ? null : request.videoSeconds();

        Question question = questionRepository.save(new Question(category, classroom, homework, lecture, videoSeconds, student,
                request.title().strip(), request.content().strip()));

        String at = videoSeconds == null ? "" : " (영상 %s)".formatted(clockText(videoSeconds));
        notificationService.notify(classroom.getTeacher().getId(), NotificationType.QUESTION_CREATED,
                TargetType.QUESTION, question.getId(),
                "%s 학생이 %s 올렸습니다: %s%s".formatted(student.getName(),
                        category == QuestionCategory.CONCERN ? "고민을" : "질문을", question.getTitle(), at),
                EmailPolicy.IMMEDIATE);
        return toDetail(question, List.of());
    }

    /** 선생님은 반 전체 질문, 학생은 자기 질문만 본다 */
    @Transactional(readOnly = true)
    public PageResponse<QuestionSummary> list(Long classroomId, int page, int size, AuthMember me) {
        guard.accessibleClassroom(classroomId, me);
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        if (me.isStudent()) {
            return PageResponse.from(questionRepository.findSummariesByStudent(classroomId, me.id(), pageable));
        }
        return PageResponse.from(questionRepository.findSummaries(classroomId, pageable));
    }

    /** 강의 화면의 질문 목록. 선생님은 전체, 학생은 자기 질문만 (강의를 볼 수 있어야 한다) */
    @Transactional(readOnly = true)
    public List<QuestionSummary> listForLecture(Long lectureId, AuthMember me) {
        lectureService.get(lectureId, me);
        Pageable limit = PageRequest.of(0, LECTURE_QUESTION_LIMIT);
        return me.isStudent()
                ? questionRepository.findSummariesByLectureAndStudent(lectureId, me.id(), limit)
                : questionRepository.findSummariesByLecture(lectureId, limit);
    }

    @Transactional(readOnly = true)
    public QuestionDetail get(Long questionId, AuthMember me) {
        Question question = guard.readableQuestion(questionId, me);
        List<AnswerView> answers = answerRepository.findWithTeacherByQuestionId(questionId).stream()
                .map(AnswerView::from)
                .toList();
        return toDetail(question, answers);
    }

    /** 선생님이 답변을 달면 학생에게 사이트 알림만 간다 */
    public AnswerView answer(Long questionId, AnswerRequest request, AuthMember me) {
        Question question = guard.ownedQuestion(questionId, me);
        Member teacher = memberRepository.findById(me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        Answer answer = answerRepository.save(new Answer(question, teacher, request.content().strip()));
        question.markAnswered();

        notificationService.notify(question.getStudent().getId(), NotificationType.ANSWER_CREATED,
                TargetType.QUESTION, question.getId(),
                "질문 '%s'에 답변이 달렸습니다.".formatted(question.getTitle()), EmailPolicy.NONE);
        return AnswerView.from(answer);
    }

    /** 질문한 학생이 답변을 화면에서 봤을 때 부른다 */
    public void markAnswersSeen(Long questionId, AnswersSeenRequest request, AuthMember me) {
        if (!me.isStudent()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        guard.readableQuestion(questionId, me);
        answerRepository.markSeen(questionId, request.lastAnswerId(), LocalDateTime.now(clock));
    }

    private Homework resolveHomework(Long classroomId, Long homeworkId) {
        if (homeworkId == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        return homeworkRepository.findWithClassroomById(homeworkId)
                .filter(h -> h.getClassroom().getId().equals(classroomId) && h.isPublished(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    /** 숙제를 고른 질문은 숙제 질문이어야 한다 */
    private static QuestionCategory resolveCategory(QuestionRequest request) {
        if (request.category() == null) {
            return request.homeworkId() == null ? QuestionCategory.GENERAL : QuestionCategory.HOMEWORK;
        }
        if (request.homeworkId() != null && request.category() != QuestionCategory.HOMEWORK) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "숙제는 숙제 질문에만 붙일 수 있어요.");
        }
        return request.category();
    }

    /** 강의 질문이면 이 반 강의이고 학생이 볼 수 있는 강의여야 한다. 시점만 있고 강의가 없으면 잘못된 요청 */
    private Lecture resolveLecture(Long classroomId, QuestionRequest request, AuthMember me) {
        if (request.lectureId() == null) {
            if (request.videoSeconds() != null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "영상 시점은 강의 질문에만 붙일 수 있어요.");
            }
            return null;
        }
        LectureView lecture = lectureService.get(request.lectureId(), me);
        if (!lecture.classroomId().equals(classroomId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return lectureRepository.getReferenceById(lecture.id());
    }

    /** 200 -> "3:20", 3725 -> "1:02:05" */
    static String clockText(int seconds) {
        int h = seconds / 3600;
        int m = seconds % 3600 / 60;
        int s = seconds % 60;
        return h > 0 ? "%d:%02d:%02d".formatted(h, m, s) : "%d:%02d".formatted(m, s);
    }

    private QuestionDetail toDetail(Question question, List<AnswerView> answers) {
        Homework homework = question.getHomework();
        Lecture lecture = question.getLecture();
        return new QuestionDetail(question.getId(), question.getClassroom().getId(),
                homework == null ? null : homework.getId(),
                lecture == null ? null : lecture.getId(),
                lecture == null ? null : lecture.getTitle(),
                lecture == null ? null : question.getVideoSeconds(),
                question.getStudent().getId(), question.getStudent().getName(),
                question.getTitle(), question.getContent(), question.getCategory(),
                question.getStatus(), question.getCreatedAt(), answers);
    }
}
