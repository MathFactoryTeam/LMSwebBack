package com.academy.lms.signup;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class SignupDtos {

    private SignupDtos() {
    }

    /** 학생 회원가입: 아이디, 비밀번호, 반, 이름, 휴대폰 번호 */
    public record SignupForm(
            @NotBlank @Pattern(regexp = "^[a-zA-Z0-9_.-]{4,50}$") String loginId,
            @NotBlank @Size(min = 8, max = 64) String password,
            @NotNull Long classroomId,
            @NotBlank @Size(max = 50) String name,
            @NotBlank @Size(max = 20) String phone) {
    }

    public record SignupResult(Long requestId, SignupStatus status) {
    }

    /**
     * 승인 시 선생님이 보호자 동의를 확인했는지 표시한다.
     * 만 14세 미만은 보호자 동의가 필요하며, 학생 본인이 누르는 체크박스로는 확인이 되지 않기 때문이다.
     */
    public record ApproveForm(Boolean guardianConsentConfirmed) {
    }

    public record SignupRequestView(
            Long id,
            String loginId,
            String name,
            String phone,
            Long classroomId,
            String classroomName,
            SignupStatus status,
            LocalDateTime requestedAt) {

        public static SignupRequestView from(SignupRequest request) {
            return new SignupRequestView(request.getId(), request.getLoginId(), request.getName(),
                    request.getPhone(), request.getClassroom().getId(), request.getClassroom().getName(), request.getStatus(),
                    request.getCreatedAt());
        }
    }
}
