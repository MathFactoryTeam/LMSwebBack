package com.academy.lms.signup;

import com.academy.lms.classroom.PublicClassroom;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.signup.SignupDtos.ApproveForm;
import com.academy.lms.signup.SignupDtos.SignupForm;
import com.academy.lms.signup.SignupDtos.SignupRequestView;
import com.academy.lms.signup.SignupDtos.SignupResult;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SignupController {

    private final SignupService signupService;

    public SignupController(SignupService signupService) {
        this.signupService = signupService;
    }

    /** 로그인 없이 호출한다 (SecurityConfig 에서 허용) */
    @GetMapping("/api/public/classrooms")
    public List<PublicClassroom> publicClassrooms() {
        return signupService.publicClassrooms();
    }

    /** 로그인 없이 호출한다. IP 단위 요청 제한이 걸린다 */
    @PostMapping("/api/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public SignupResult signup(@Valid @RequestBody SignupForm form) {
        return signupService.signup(form);
    }

    @GetMapping("/api/signup-requests")
    public List<SignupRequestView> pending(@AuthenticationPrincipal AuthMember me) {
        return signupService.pending(me);
    }

    @PostMapping("/api/signup-requests/{requestId}/approve")
    public SignupRequestView approve(@AuthenticationPrincipal AuthMember me, @PathVariable Long requestId,
                                     @RequestBody(required = false) ApproveForm form) {
        return signupService.approve(requestId, form, me);
    }

    @PostMapping("/api/signup-requests/{requestId}/reject")
    public SignupRequestView reject(@AuthenticationPrincipal AuthMember me, @PathVariable Long requestId) {
        return signupService.reject(requestId, me);
    }
}
