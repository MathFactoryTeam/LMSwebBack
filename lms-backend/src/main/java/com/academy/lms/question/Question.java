package com.academy.lms.question;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.common.BaseTimeEntity;
import com.academy.lms.homework.Homework;
import com.academy.lms.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "question")
public class Question extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "question_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    /** 숙제와 관련된 질문일 때만 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "homework_id")
    private Homework homework;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Member student;

    @Column(nullable = false, length = 200)
    private String title;

    @Lob
    @Column(nullable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionStatus status;

    protected Question() {
    }

    public Question(Classroom classroom, Homework homework, Member student, String title, String content) {
        this.classroom = classroom;
        this.homework = homework;
        this.student = student;
        this.title = title;
        this.content = content;
        this.status = QuestionStatus.OPEN;
    }

    public boolean isAskedBy(Long memberId) {
        return student.getId().equals(memberId);
    }

    public void markAnswered() {
        this.status = QuestionStatus.ANSWERED;
    }

    public Long getId() {
        return id;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public Homework getHomework() {
        return homework;
    }

    public Member getStudent() {
        return student;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public QuestionStatus getStatus() {
        return status;
    }
}
