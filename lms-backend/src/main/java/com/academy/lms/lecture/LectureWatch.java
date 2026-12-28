package com.academy.lms.lecture;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 학생 한 명의 강의 재생 기록: 마지막 재생 시각과 재생 중 화면을 벗어난 횟수 */
@Entity
@Table(name = "lecture_watch")
public class LectureWatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "watch_id")
    private Long id;

    @Column(name = "lecture_id", nullable = false)
    private Long lectureId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "leave_count", nullable = false)
    private int leaveCount;

    @Column(name = "last_played_at", nullable = false)
    private LocalDateTime lastPlayedAt;

    @Column(name = "last_left_at")
    private LocalDateTime lastLeftAt;

    protected LectureWatch() {
    }

    public LectureWatch(Long lectureId, Long studentId, LocalDateTime playedAt, boolean left) {
        this.lectureId = lectureId;
        this.studentId = studentId;
        this.lastPlayedAt = playedAt;
        this.leaveCount = left ? 1 : 0;
        this.lastLeftAt = left ? playedAt : null;
    }

    public Long getStudentId() {
        return studentId;
    }

    public int getLeaveCount() {
        return leaveCount;
    }

    public LocalDateTime getLastPlayedAt() {
        return lastPlayedAt;
    }

    public LocalDateTime getLastLeftAt() {
        return lastLeftAt;
    }
}
