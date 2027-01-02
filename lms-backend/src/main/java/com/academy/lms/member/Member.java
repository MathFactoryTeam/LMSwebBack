package com.academy.lms.member;

import com.academy.lms.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "member")
public class Member extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    @Column(name = "login_id", nullable = false, length = 50, unique = true)
    private String loginId;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "member_role", nullable = false, length = 20)
    private Role role;

    /** 선생님만 입력한다. 학생에게는 메일을 보내지 않으므로 받지 않는다. */
    @Column(length = 255)
    private String email;

    /** 학생 휴대폰 번호 (숫자만). 학생 본인과 담당 선생님만 본다 */
    @Column(length = 20)
    private String phone;

    /** 만 14세 미만 학생의 보호자 동의 시각 */
    @Column(name = "guardian_consent_at")
    private LocalDateTime guardianConsentAt;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(nullable = false)
    private boolean active = true;

    /** 초기화한 비밀번호를 아직 쓰고 있다. 학생이 직접 바꾸면 풀린다 */
    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "password_reset", nullable = false)
    private boolean passwordReset = false;

    protected Member() {
    }

    private Member(String loginId, String passwordHash, String name, Role role, String email, String phone,
                   LocalDateTime guardianConsentAt) {
        this.loginId = loginId;
        this.passwordHash = passwordHash;
        this.name = name;
        this.role = role;
        this.email = email;
        this.phone = phone;
        this.guardianConsentAt = guardianConsentAt;
    }

    public static Member student(String loginId, String passwordHash, String name, String phone,
                                 LocalDateTime guardianConsentAt) {
        return new Member(loginId, passwordHash, name, Role.STUDENT, null, phone, guardianConsentAt);
    }

    public static Member teacher(String loginId, String passwordHash, String name, String email) {
        return new Member(loginId, passwordHash, name, Role.TEACHER, email, null, null);
    }

    public static Member admin(String loginId, String passwordHash, String name) {
        return new Member(loginId, passwordHash, name, Role.ADMIN, null, null, null);
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.passwordReset = false;
    }

    /** 선생님이나 관리자가 초기 비밀번호로 되돌린다 */
    public void resetPassword(String resetPasswordHash) {
        this.passwordHash = resetPasswordHash;
        this.passwordReset = true;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    /** 숫자만 남긴 번호를 받는다 (PhoneNumbers 로 검사한 값) */
    public void changePhone(String normalizedPhone) {
        this.phone = normalizedPhone;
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

    public Role getRole() {
        return role;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public LocalDateTime getGuardianConsentAt() {
        return guardianConsentAt;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isPasswordReset() {
        return passwordReset;
    }
}
