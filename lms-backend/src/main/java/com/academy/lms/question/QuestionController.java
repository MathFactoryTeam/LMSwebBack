package com.academy.lms.question;

import com.academy.lms.global.common.PageResponse;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.question.QuestionDtos.AnswerRequest;
import com.academy.lms.question.QuestionDtos.AnswerView;
import com.academy.lms.question.QuestionDtos.AnswersSeenRequest;
import com.academy.lms.question.QuestionDtos.QuestionDetail;
import com.academy.lms.question.QuestionDtos.QuestionRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @PostMapping("/api/classrooms/{classroomId}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionDetail create(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId,
                                 @Valid @RequestBody QuestionRequest request) {
        return questionService.create(classroomId, request, me);
    }

    @GetMapping("/api/classrooms/{classroomId}/questions")
    public PageResponse<QuestionSummary> list(@AuthenticationPrincipal AuthMember me,
                                              @PathVariable Long classroomId,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return questionService.list(classroomId, page, size, me);
    }

    /** 강의 화면 옆 질문 목록 (영상 시점 순서) */
    @GetMapping("/api/lectures/{lectureId}/questions")
    public List<QuestionSummary> lectureQuestions(@AuthenticationPrincipal AuthMember me,
                                                  @PathVariable Long lectureId) {
        return questionService.listForLecture(lectureId, me);
    }

    @GetMapping("/api/questions/{questionId}")
    public QuestionDetail get(@AuthenticationPrincipal AuthMember me, @PathVariable Long questionId) {
        return questionService.get(questionId, me);
    }

    @PostMapping("/api/questions/{questionId}/answers")
    @ResponseStatus(HttpStatus.CREATED)
    public AnswerView answer(@AuthenticationPrincipal AuthMember me, @PathVariable Long questionId,
                             @Valid @RequestBody AnswerRequest request) {
        return questionService.answer(questionId, request, me);
    }

    /** 질문한 학생이 답변을 확인했다고 기록한다 */
    @PostMapping("/api/questions/{questionId}/answers/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void answersSeen(@AuthenticationPrincipal AuthMember me, @PathVariable Long questionId,
                            @Valid @RequestBody AnswersSeenRequest request) {
        questionService.markAnswersSeen(questionId, request, me);
    }
}
