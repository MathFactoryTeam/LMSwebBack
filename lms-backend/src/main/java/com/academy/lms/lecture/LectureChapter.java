package com.academy.lms.lecture;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** 강의 타임라인 한 줄: 영상 startSeconds 초부터 title 내용 */
@Embeddable
public class LectureChapter {

    @Column(name = "start_seconds", nullable = false)
    private int startSeconds;

    @Column(nullable = false, length = 100)
    private String title;

    protected LectureChapter() {
    }

    public LectureChapter(int startSeconds, String title) {
        this.startSeconds = startSeconds;
        this.title = title;
    }

    public int getStartSeconds() {
        return startSeconds;
    }

    public String getTitle() {
        return title;
    }
}
