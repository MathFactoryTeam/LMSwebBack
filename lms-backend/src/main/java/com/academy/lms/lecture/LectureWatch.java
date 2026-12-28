package com.academy.lms.lecture;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDateTime;

/** 학생 한 명의 강의 재생 기록: 마지막 재생 시각, 재생 중 화면을 벗어난 횟수, 강의 화면에 머문 시간 */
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

    /** 강의를 열기만 하고 재생하지 않았으면 비어 있다 */
    @Column(name = "last_played_at")
    private LocalDateTime lastPlayedAt;

    @Column(name = "last_left_at")
    private LocalDateTime lastLeftAt;

    @Column(name = "stay_seconds", nullable = false)
    private int staySeconds;

    @Column(name = "last_stay_at")
    private LocalDateTime lastStayAt;

    protected LectureWatch() {
    }

    public LectureWatch(Long lectureId, Long studentId) {
        this.lectureId = lectureId;
        this.studentId = studentId;
    }

    public void play(LocalDateTime now) {
        this.lastPlayedAt = now;
    }

    /** 이탈은 재생 중에만 생기므로, 재생 기록이 없으면 함께 채운다 */
    public void leave(LocalDateTime now) {
        this.leaveCount++;
        this.lastLeftAt = now;
        if (lastPlayedAt == null) {
            this.lastPlayedAt = now;
        }
    }

    /**
     * 화면에 머문 시간을 더한다. 창을 여러 개 띄워도 실제로 흐른 시간보다 많이 쌓이지 않게
     * 직전 기록부터 지난 시간(전송 지연 2초 여유)까지만 인정한다.
     */
    public void stay(int seconds, LocalDateTime now) {
        long allowed = lastStayAt == null ? seconds : Math.max(0, Duration.between(lastStayAt, now).toSeconds() + 2);
        this.staySeconds += (int) Math.min(seconds, allowed);
        this.lastStayAt = now;
    }

    public Long getStudentId() {
        return studentId;
    }

    public int getLeaveCount() {
        return leaveCount;
    }

    public int getStaySeconds() {
        return staySeconds;
    }

    public LocalDateTime getLastPlayedAt() {
        return lastPlayedAt;
    }

    public LocalDateTime getLastLeftAt() {
        return lastLeftAt;
    }
}
