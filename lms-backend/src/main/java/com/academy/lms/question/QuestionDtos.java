package com.academy.lms.question;

import com.academy.lms.lecture.LectureDtos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class QuestionDtos {

    private QuestionDtos() {
    }

    /**
     * category: 비우면 homeworkId 가 있을 때 숙제 질문, 없으면 일반 질문.
     * homeworkId: 어느 숙제에 대한 질문인지 (숙제 질문이어도 비울 수 있다). lectureId: 강의를 보다가 올린 질문일 때.
     * videoSeconds: 강의 영상 몇 초 부분인지 (lectureId 가 있을 때만, 없으면 강의 전체에 대한 질문)
     */
    public record QuestionRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 5000) String content,
            Long homeworkId,
            Long lectureId,
            @Min(0) @Max(LectureDtos.MAX_SECONDS) Integer videoSeconds,
            QuestionCategory category) {
    }

    public record AnswerRequest(@NotBlank @Size(max = 5000) String content) {
    }

    /** 학생이 화면에서 본 마지막 답변. 그 사이 새로 달린 답변까지 확인한 것으로 치지 않기 위해 받는다 */
    public record AnswersSeenRequest(@NotNull Long lastAnswerId) {
    }

    /** seenAt: 학생이 처음 확인한 시각. seenTracked 가 false 이고 seenAt 도 없으면 확인 여부를 알 수 없는 옛 답변이다 */
    public record AnswerView(Long id, String teacherName, String content, LocalDateTime createdAt,
                             LocalDateTime seenAt, boolean seenTracked) {

        public static AnswerView from(Answer answer) {
            return new AnswerView(answer.getId(), answer.getTeacher().getName(), answer.getContent(),
                    answer.getCreatedAt(), answer.getSeenAt(), answer.isSeenTracked());
        }
    }

    public record QuestionDetail(
            Long id,
            Long classroomId,
            Long homeworkId,
            Long lectureId,
            String lectureTitle,
            Integer videoSeconds,
            Long studentId,
            String studentName,
            String title,
            String content,
            QuestionCategory category,
            QuestionStatus status,
            LocalDateTime createdAt,
            List<AnswerView> answers) {
    }
}
