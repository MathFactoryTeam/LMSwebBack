package com.academy.lms.homework;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.common.BaseTimeEntity;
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
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "homework")
public class Homework extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "homework_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @Column(nullable = false, length = 200)
    private String title;

    @Lob
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "submission_type", nullable = false, length = 20)
    private SubmissionType submissionType;

    @Column(name = "max_photos", nullable = false)
    private int maxPhotos;

    /** 이 시각부터 학생에게 보인다. 조회할 때 거르므로 공개 스케줄러가 필요 없다. */
    @Column(name = "publish_at", nullable = false)
    private LocalDateTime publishAt;

    @Column(name = "due_at", nullable = false)
    private LocalDateTime dueAt;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "allow_late", nullable = false)
    private boolean allowLate;

    protected Homework() {
    }

    public Homework(Classroom classroom, String title, String description, SubmissionType submissionType,
                    int maxPhotos, LocalDateTime publishAt, LocalDateTime dueAt, boolean allowLate) {
        this.classroom = classroom;
        this.title = title;
        this.description = description;
        this.submissionType = submissionType;
        this.maxPhotos = maxPhotos;
        this.publishAt = publishAt;
        this.dueAt = dueAt;
        this.allowLate = allowLate;
    }

    public void update(String title, String description, int maxPhotos, LocalDateTime publishAt,
                       LocalDateTime dueAt, boolean allowLate) {
        this.title = title;
        this.description = description;
        this.maxPhotos = maxPhotos;
        this.publishAt = publishAt;
        this.dueAt = dueAt;
        this.allowLate = allowLate;
    }

    public boolean isPublished(LocalDateTime now) {
        return !publishAt.isAfter(now);
    }

    public boolean isLateAt(LocalDateTime now) {
        return now.isAfter(dueAt);
    }

    /** 마감 전이거나, 지각 제출을 허용한 숙제면 제출을 받는다 */
    public boolean acceptsSubmissionAt(LocalDateTime now) {
        return !isLateAt(now) || allowLate;
    }

    public Long getId() {
        return id;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public SubmissionType getSubmissionType() {
        return submissionType;
    }

    public int getMaxPhotos() {
        return maxPhotos;
    }

    public LocalDateTime getPublishAt() {
        return publishAt;
    }

    public LocalDateTime getDueAt() {
        return dueAt;
    }

    public boolean isAllowLate() {
        return allowLate;
    }
}
