package com.academy.lms.submission;

import com.academy.lms.global.common.BaseTimeEntity;
import com.academy.lms.homework.Homework;
import com.academy.lms.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "submission")
public class Submission extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "submission_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "homework_id", nullable = false)
    private Homework homework;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Member student;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubmissionStatus status;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(nullable = false)
    private boolean late;

    /** 학생이 사진을 고치는 순간 선생님이 피드백을 저장하는 경우 등 동시 수정을 막는다 */
    @Version
    @Column(nullable = false)
    private Long version;

    protected Submission() {
    }

    private Submission(Homework homework, Member student) {
        this.homework = homework;
        this.student = student;
        this.status = SubmissionStatus.UPLOADING;
    }

    public static Submission start(Homework homework, Member student) {
        return new Submission(homework, student);
    }

    public void submit(LocalDateTime now, boolean late) {
        this.status = SubmissionStatus.SUBMITTED;
        this.submittedAt = now;
        this.late = late;
    }

    /** 제출된 사진을 모두 지우면 다시 미제출 상태가 된다 */
    public void revertToUploading() {
        if (status == SubmissionStatus.SUBMITTED) {
            this.status = SubmissionStatus.UPLOADING;
        }
    }

    public void markReviewed() {
        this.status = SubmissionStatus.REVIEWED;
    }

    public boolean isReviewed() {
        return status == SubmissionStatus.REVIEWED;
    }

    public boolean isVisibleToTeacher() {
        return status != SubmissionStatus.UPLOADING;
    }

    /** 화면 표시용 상태. 업로드만 하고 제출 완료 전이면 아직 미제출로 본다 */
    public String displayStatus() {
        return status == SubmissionStatus.UPLOADING ? "NOT_SUBMITTED" : status.name();
    }

    public Long getId() {
        return id;
    }

    public Homework getHomework() {
        return homework;
    }

    public Member getStudent() {
        return student;
    }

    public SubmissionStatus getStatus() {
        return status;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public boolean isLate() {
        return late;
    }
}
