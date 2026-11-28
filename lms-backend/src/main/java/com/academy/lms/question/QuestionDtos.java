package com.academy.lms.question;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class QuestionDtos {

    private QuestionDtos() {
    }

    public record QuestionRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 5000) String content,
            Long homeworkId) {
    }

    public record AnswerRequest(@NotBlank @Size(max = 5000) String content) {
    }

    public record AnswerView(Long id, String teacherName, String content, LocalDateTime createdAt) {

        public static AnswerView from(Answer answer) {
            return new AnswerView(answer.getId(), answer.getTeacher().getName(), answer.getContent(),
                    answer.getCreatedAt());
        }
    }

    public record QuestionDetail(
            Long id,
            Long classroomId,
            Long homeworkId,
            Long studentId,
            String studentName,
            String title,
            String content,
            QuestionStatus status,
            LocalDateTime createdAt,
            List<AnswerView> answers) {
    }
}
