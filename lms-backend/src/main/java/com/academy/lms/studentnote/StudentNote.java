package com.academy.lms.studentnote;

import com.academy.lms.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 선생님이 학생마다 적는 메모 (보호자 연락처, 기타 사항).
 * 학생용 API 어디에서도 이 엔티티를 읽지 않는다. 읽고 쓰는 곳은 StudentNoteService 하나뿐이다.
 */
@Entity
@Table(name = "student_note")
public class StudentNote extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "note_id")
    private Long id;

    @Column(name = "teacher_id", nullable = false)
    private Long teacherId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "parent_phone", length = 20)
    private String parentPhone;

    @Column(length = 2000)
    private String memo;

    protected StudentNote() {
    }

    public StudentNote(Long teacherId, Long studentId) {
        this.teacherId = teacherId;
        this.studentId = studentId;
    }

    public void update(String parentPhone, String memo) {
        this.parentPhone = parentPhone;
        this.memo = memo;
    }

    public String getParentPhone() {
        return parentPhone;
    }

    public String getMemo() {
        return memo;
    }
}
