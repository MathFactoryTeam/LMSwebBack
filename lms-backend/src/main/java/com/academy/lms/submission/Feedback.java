package com.academy.lms.submission;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "feedback")
public class Feedback extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "feedback_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, unique = true)
    private Submission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Member teacher;

    @Lob
    @Column(nullable = false)
    private String content;

    @Column(precision = 5, scale = 1)
    private BigDecimal score;

    protected Feedback() {
    }

    public Feedback(Submission submission, Member teacher, String content, BigDecimal score) {
        this.submission = submission;
        this.teacher = teacher;
        this.content = content;
        this.score = score;
    }

    public void update(Member teacher, String content, BigDecimal score) {
        this.teacher = teacher;
        this.content = content;
        this.score = score;
    }

    public Long getId() {
        return id;
    }

    public Submission getSubmission() {
        return submission;
    }

    public Member getTeacher() {
        return teacher;
    }

    public String getContent() {
        return content;
    }

    public BigDecimal getScore() {
        return score;
    }
}
