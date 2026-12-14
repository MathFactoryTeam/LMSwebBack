package com.academy.lms.lecture;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** 반에 올린 유튜브 강의. 영상 주소 대신 영상 ID(11자)만 저장한다 */
@Entity
@Table(name = "lecture")
public class Lecture extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "lecture_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "video_id", nullable = false, length = 11)
    private String videoId;

    /** 선생님이 적는 강의 설명 (없어도 된다) */
    @Column(length = 2000)
    private String description;

    protected Lecture() {
    }

    public Lecture(Classroom classroom, String title, String videoId, String description) {
        this.classroom = classroom;
        this.title = title;
        this.videoId = videoId;
        this.description = description;
    }

    public void update(String title, String videoId, String description) {
        this.title = title;
        this.videoId = videoId;
        this.description = description;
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

    public String getVideoId() {
        return videoId;
    }

    public String getDescription() {
        return description;
    }
}
