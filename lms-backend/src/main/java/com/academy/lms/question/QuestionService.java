package com.academy.lms.question;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.common.PageResponse;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.Homework;
import com.academy.lms.homework.HomeworkRepository;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.notification.NotificationType;
import com.academy.lms.notification.TargetType;
import com.academy.lms.question.QuestionDtos.AnswerRequest;
import com.academy.lms.question.QuestionDtos.AnswerView;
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

    private final AccessGuard guard;
    private final QuestionRepository questionRepository;
    private final AnswerRepository answerRepository;
    private final HomeworkRepository homeworkRepository;
    private final MemberRepository memberRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public QuestionService(AccessGuard guard, QuestionRepository questionRepository,
                           AnswerRepository answerRepository, HomeworkRepository homeworkRepository,
                           MemberRepository memberRepository, NotificationService notificationService,
                           Clock clock) {
        this.guard = guard;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.homeworkRepository = homeworkRepository;
        this.memberRepository = memberRepository;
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

        Question question = questionRepository.save(new Question(classroom, homework, student,
                request.title().strip(), request.content().strip()));

        notificationService.notify(classroom.getTeacher().getId(), NotificationType.QUESTION_CREATED,
                TargetType.QUESTION, question.getId(),
                "%s 학생이 질문을 올렸습니다: %s".formatted(student.getName(), question.getTitle()),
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

    private Homework resolveHomework(Long classroomId, Long homeworkId) {
        if (homeworkId == null) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        return homeworkRepository.findWithClassroomById(homeworkId)
                .filter(h -> h.getClassroom().getId().equals(classroomId) && h.isPublished(now))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    private QuestionDetail toDetail(Question question, List<AnswerView> answers) {
        Homework homework = question.getHomework();
        return new QuestionDetail(question.getId(), question.getClassroom().getId(),
                homework == null ? null : homework.getId(),
                question.getStudent().getId(), question.getStudent().getName(),
                question.getTitle(), question.getContent(), question.getStatus(), question.getCreatedAt(), answers);
    }
}
