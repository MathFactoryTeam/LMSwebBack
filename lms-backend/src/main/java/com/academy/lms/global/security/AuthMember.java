package com.academy.lms.global.security;

import com.academy.lms.member.Role;

/** 토큰에서 꺼낸 로그인 사용자. 컨트롤러에서 @AuthenticationPrincipal 로 받는다. */
public record AuthMember(Long id, Role role) {

    public boolean isStudent() {
        return role == Role.STUDENT;
    }

    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
