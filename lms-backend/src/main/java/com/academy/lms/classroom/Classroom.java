package com.academy.lms.classroom;

import com.academy.lms.global.common.BaseTimeEntity;
import com.academy.lms.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "classroom")
public class Classroom extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "classroom_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private Member teacher;

    /** 반 삭제는 숨김 처리다. 숙제, 제출, 질문 기록은 남는다 */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    protected Classroom() {
    }

    public Classroom(String name, Member teacher) {
        this.name = name;
        this.teacher = teacher;
    }

    /** 지연 로딩 프록시에서도 ID 조회는 추가 쿼리를 만들지 않는다 */
    public boolean isTaughtBy(Long memberId) {
        return teacher.getId().equals(memberId);
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void softDelete(LocalDateTime now) {
        this.deletedAt = now;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Member getTeacher() {
        return teacher;
    }
}
