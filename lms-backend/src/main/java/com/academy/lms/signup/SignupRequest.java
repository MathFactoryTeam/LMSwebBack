package com.academy.lms.signup;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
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
import java.time.LocalDateTime;

/**
 * 학생 가입 요청. 승인되기 전까지는 MEMBER 를 만들지 않으므로, 승인 대기 중인 아이디로는 로그인할 수 없다.
 * 비밀번호 해시는 승인 시 MEMBER 로 옮기고, 처리가 끝나면 이 테이블에서는 지운다.
 */
@Entity
@Table(name = "signup_request")
public class SignupRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long id;

    @Column(name = "login_id", nullable = false, length = 50)
    private String loginId;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(length = 20)
    private String phone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SignupStatus status;

    /** 승인으로 만들어진 회원 */
    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    protected SignupRequest() {
    }

    public SignupRequest(String loginId, String passwordHash, String name, String phone, Classroom classroom) {
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.name = name;
        this.phone = phone;
        this.classroom = classroom;
        this.status = SignupStatus.PENDING;
    }

    public boolean isPending() {
        return status == SignupStatus.PENDING;
    }

    public void approve(Long memberId, Long teacherId, LocalDateTime now) {
        this.status = SignupStatus.APPROVED;
        this.memberId = memberId;
        decide(teacherId, now);
    }

    public void reject(Long teacherId, LocalDateTime now) {
        this.status = SignupStatus.REJECTED;
        decide(teacherId, now);
    }

    private void decide(Long teacherId, LocalDateTime now) {
        this.decidedBy = teacherId;
        this.decidedAt = now;
        this.passwordHash = null;
    }

    public Long getId() {
        return id;
    }

    public String getLoginId() {
        return loginId;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public Classroom getClassroom() {
        return classroom;
    }

    public SignupStatus getStatus() {
        return status;
    }

    public Long getMemberId() {
        return memberId;
    }

    public LocalDateTime getDecidedAt() {
        return decidedAt;
    }
}
