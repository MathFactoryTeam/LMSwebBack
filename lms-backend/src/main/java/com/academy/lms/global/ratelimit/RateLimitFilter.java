package com.academy.lms.global.ratelimit;

import com.academy.lms.global.config.AppProperties;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.error.ErrorResponse;
import com.academy.lms.global.security.AuthMember;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청 제한. 로그인한 사용자는 사용자별로, 로그인 전 요청은 IP별로 버킷을 둔다.
 *
 * 학원 와이파이에서는 학생 수십 명이 같은 공인 IP로 보이므로, IP 단위 제한만 두면 정상 학생이 같이 막힌다.
 * 그래서 로그인 후 요청은 IP가 아니라 사용자 ID 기준으로 제한하고, IP 제한은 로그인 전 요청에만 넉넉하게 건다.
 * 클라이언트 IP는 Nginx 가 넘긴 X-Forwarded-For 를 쓴다 (8080 포트를 Nginx 에만 열어 둬야 위조할 수 없다).
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private final AppProperties.RateLimit properties;
    private final ObjectMapper objectMapper;
    /** 오래 안 쓴 버킷은 저절로 사라진다 (메모리 누수 방지) */
    private final Cache<String, TokenBucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10))
            .maximumSize(200_000)
            .build();

    public RateLimitFilter(AppProperties.RateLimit properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long waitMillis = bucketFor(request).tryConsume();
        if (waitMillis > 0) {
            reject(response, waitMillis);
            return;
        }
        chain.doFilter(request, response);
    }

    private TokenBucket bucketFor(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthMember member) {
            return bucket("u:" + member.id(), properties.userCapacity(), properties.userRefillPerSecond());
        }
        String ip = request.getRemoteAddr();
        String path = request.getRequestURI();
        if ("POST".equals(request.getMethod()) && "/api/auth/login".equals(path)) {
            return bucket("login:" + ip, properties.loginCapacity(), properties.loginRefillPerSecond());
        }
        if ("POST".equals(request.getMethod()) && "/api/auth/signup".equals(path)) {
            return bucket("signup:" + ip, properties.signupCapacity(), properties.signupRefillPerSecond());
        }
        return bucket("anon:" + ip, properties.anonymousCapacity(), properties.anonymousRefillPerSecond());
    }

    private TokenBucket bucket(String key, int capacity, double refillPerSecond) {
        return buckets.get(key, k -> new TokenBucket(capacity, refillPerSecond, System::nanoTime));
    }

    private void reject(HttpServletResponse response, long waitMillis) throws IOException {
        response.setStatus(ErrorCode.TOO_MANY_REQUESTS.status().value());
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, (waitMillis + 999) / 1000)));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ErrorResponse.of(ErrorCode.TOO_MANY_REQUESTS));
    }
}
