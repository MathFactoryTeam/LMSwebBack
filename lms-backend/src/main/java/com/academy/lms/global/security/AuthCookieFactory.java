package com.academy.lms.global.security;

import com.academy.lms.global.config.AppProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 토큰 쿠키는 HttpOnly(자바스크립트로 읽기 불가), Secure(HTTPS만), SameSite=Strict(다른 사이트에서 보낸 요청에 안 붙음).
 * app.example.com 과 api.example.com 은 같은 사이트로 취급되므로 Strict 로도 동작한다.
 */
@Component
public class AuthCookieFactory {

    private final AppProperties.Jwt jwt;
    private final AppProperties.Cookie cookie;

    public AuthCookieFactory(AppProperties.Jwt jwt, AppProperties.Cookie cookie) {
        this.jwt = jwt;
        this.cookie = cookie;
    }

    public ResponseCookie issue(String token) {
        return base(token).maxAge(jwt.expiration()).build();
    }

    public ResponseCookie clear() {
        return base("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(jwt.cookieName(), value)
                .httpOnly(true)
                .secure(cookie.secure())
                .sameSite("Strict")
                .path("/");
        if (StringUtils.hasText(cookie.domain())) {
            builder.domain(cookie.domain());
        }
        return builder;
    }
}
