package com.academy.lms.lecture;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.common.BaseTimeEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.hibernate.annotations.BatchSize;
import org.hibernate.type.NumericBooleanConverter;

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

    /** true 면 반 학생 모두, false 면 studentIds 에 있는 학생만 본다 */
    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "target_all", nullable = false)
    private boolean targetAll = true;

    @ElementCollection
    @CollectionTable(name = "lecture_student", joinColumns = @JoinColumn(name = "lecture_id"))
    @Column(name = "student_id", nullable = false)
    @BatchSize(size = 50)
    private Set<Long> studentIds = new HashSet<>();

    /** 타임라인. 영상 시간 순서 */
    @ElementCollection
    @CollectionTable(name = "lecture_chapter", joinColumns = @JoinColumn(name = "lecture_id"))
    @OrderBy("startSeconds asc")
    @BatchSize(size = 50)
    private List<LectureChapter> chapters = new ArrayList<>();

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

    /** 볼 학생: all 이면 반 전체 (studentIds 는 비운다) */
    public void changeAudience(boolean all, Collection<Long> students) {
        this.targetAll = all;
        this.studentIds.clear();
        if (!all) {
            this.studentIds.addAll(students);
        }
    }

    public void changeChapters(List<LectureChapter> newChapters) {
        this.chapters.clear();
        this.chapters.addAll(newChapters);
    }

    /** 이 반 학생이라는 것은 따로 검사한다. 여기서는 강의 대상인지만 본다 */
    public boolean isFor(Long studentId) {
        return targetAll || studentIds.contains(studentId);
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

    public boolean isTargetAll() {
        return targetAll;
    }

    public Set<Long> getStudentIds() {
        return studentIds;
    }

    public List<LectureChapter> getChapters() {
        return chapters;
    }
}
