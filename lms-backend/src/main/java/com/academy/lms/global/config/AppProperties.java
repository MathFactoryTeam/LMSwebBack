package com.academy.lms.global.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** application.yml 의 app.* 설정 묶음 */
public final class AppProperties {

    private AppProperties() {
    }

    @ConfigurationProperties("app.jwt")
    public record Jwt(String secret, Duration expiration, String cookieName) {
    }

    @ConfigurationProperties("app.cookie")
    public record Cookie(boolean secure, String domain) {
    }

    @ConfigurationProperties("app.cors")
    public record Cors(List<String> allowedOrigins) {
    }

    @ConfigurationProperties("app.storage")
    public record Storage(
            String provider,
            String bucket,
            String region,
            Duration uploadUrlTtl,
            Duration viewUrlTtl,
            long maxFileSizeBytes,
            List<String> allowedContentTypes,
            Duration pendingTtl) {
    }

    @ConfigurationProperties("app.mail")
    public record Mail(String provider, String from, String region, String frontendUrl) {
    }

    @ConfigurationProperties("app.chat")
    public record Chat(
            String provider,
            String apiKey,
            String apiUrl,
            String model,
            int dailyLimit,
            int maxInputLength,
            int maxTokens,
            String systemPrompt) {
    }

    /**
     * 요청 제한. capacity 는 한꺼번에 허용하는 요청 수, refill 은 초당 다시 채워지는 수.
     * 학생 1명이 초당 2번 새로고침하면 대시보드 API 기준 초당 2건이므로 user 기본값(초당 10건)에 한참 못 미친다.
     */
    @ConfigurationProperties("app.rate-limit")
    public record RateLimit(
            boolean enabled,
            int userCapacity,
            double userRefillPerSecond,
            int loginCapacity,
            double loginRefillPerSecond,
            int signupCapacity,
            double signupRefillPerSecond,
            int anonymousCapacity,
            double anonymousRefillPerSecond) {
    }

    @ConfigurationProperties("app.bootstrap")
    public record Bootstrap(String adminLoginId, String adminPassword, String adminName) {
    }
}
