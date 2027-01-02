package com.academy.lms.question;

import com.academy.lms.global.common.BaseTimeEntity;
import com.academy.lms.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "answer")
public class Answer extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "answer_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Member teacher;

    @Lob
    @Column(nullable = false)
    private String content;

    /** 학생이 이 답변을 처음 확인한 시각 */
    @Column(name = "seen_at")
    private LocalDateTime seenAt;

    /** 확인 여부를 기록하는 답변인지 (1). 기능이 생기기 전 답변은 0 */
    @Column(name = "seen_tracked", nullable = false, updatable = false)
    private int seenTracked;

    protected Answer() {
    }

    public Answer(Question question, Member teacher, String content) {
        this.question = question;
        this.teacher = teacher;
        this.content = content;
        this.seenTracked = 1;
    }

    public Long getId() {
        return id;
    }

    public Question getQuestion() {
        return question;
    }

    public Member getTeacher() {
        return teacher;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getSeenAt() {
        return seenAt;
    }

    public boolean isSeenTracked() {
        return seenTracked == 1;
    }
}
