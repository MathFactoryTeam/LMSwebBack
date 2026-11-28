package com.academy.lms.member;

import com.academy.lms.global.security.AuthCookieFactory;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.MemberDtos.ChangePasswordRequest;
import com.academy.lms.member.MemberDtos.LoginRequest;
import com.academy.lms.member.MemberDtos.LoginResult;
import com.academy.lms.member.MemberDtos.MemberResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthCookieFactory cookieFactory;

    public AuthController(AuthService authService, AuthCookieFactory cookieFactory) {
        this.authService = authService;
        this.cookieFactory = cookieFactory;
    }

    @PostMapping("/login")
    public ResponseEntity<MemberResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.issue(result.token()).toString())
                .body(result.member());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookieFactory.clear().toString())
                .build();
    }

    @GetMapping("/me")
    public MemberResponse me(@AuthenticationPrincipal AuthMember me) {
        return authService.me(me);
    }

    @PatchMapping("/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal AuthMember me,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(me, request);
        return ResponseEntity.noContent().build();
    }
}
