package com.academy.lms.member;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class MemberDtos {

    private MemberDtos() {
    }

    private static final String LOGIN_ID_PATTERN = "^[a-zA-Z0-9_.-]{4,50}$";

    public record LoginRequest(@NotBlank String loginId, @NotBlank String password) {
    }

    public record LoginResult(String token, MemberResponse member) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 64) String newPassword) {
    }

    public record CreateStudentRequest(
            @NotBlank @Pattern(regexp = LOGIN_ID_PATTERN) String loginId,
            @NotBlank @Size(min = 8, max = 64) String initialPassword,
            @NotBlank @Size(max = 50) String name,
            @Size(max = 20) String phone,
            LocalDateTime guardianConsentAt) {
    }

    public record CreateTeacherRequest(
            @NotBlank @Pattern(regexp = LOGIN_ID_PATTERN) String loginId,
            @NotBlank @Size(min = 8, max = 64) String initialPassword,
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Email @Size(max = 255) String email) {
    }

    public record RenameStudentRequest(@NotBlank @Size(max = 50) String name) {
    }

    /** 초기화한 비밀번호. 선생님이 학생에게 알려 준다 */
    public record PasswordResetResult(String password) {
    }

    /** 관리자가 보는 선생님 목록 한 줄 */
    public record TeacherRow(Long id, String loginId, String name, String email, LocalDateTime createdAt) {

        public static TeacherRow from(Member teacher) {
            return new TeacherRow(teacher.getId(), teacher.getLoginId(), teacher.getName(), teacher.getEmail(),
                    teacher.getCreatedAt());
        }
    }

    /** 내 정보 화면. 선생님 메모는 들어 있지 않다 */
    public record ProfileView(String loginId, String name, Role role, String phone) {

        public static ProfileView from(Member member) {
            return new ProfileView(member.getLoginId(), member.getName(), member.getRole(), member.getPhone());
        }
    }

    /** 학생이 직접 바꿀 수 있는 항목. 이름과 반은 선생님이 승인한 값이라 바꾸지 않는다 */
    public record UpdateProfileRequest(@NotBlank @Size(max = 20) String phone) {
    }

    /** passwordReset: 초기화한 비밀번호를 아직 쓰고 있어, 화면에서 바꾸라고 안내해야 한다 */
    public record MemberResponse(Long id, String loginId, String name, Role role, boolean passwordReset) {

        public static MemberResponse from(Member member) {
            return new MemberResponse(member.getId(), member.getLoginId(), member.getName(), member.getRole(),
                    member.isPasswordReset());
        }
    }
}
