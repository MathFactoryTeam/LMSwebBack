package com.academy.lms.global.ratelimit;

import java.util.function.LongSupplier;

/**
 * 토큰 버킷. capacity 만큼 한꺼번에 쓸 수 있고(새로고침 연타 허용), 초당 refillPerSecond 개씩 다시 찬다.
 * 버킷 하나를 여러 요청이 동시에 쓰므로 synchronized 로 보호한다 (사용자별 버킷이라 경합은 거의 없다).
 */
public class TokenBucket {

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;

    private final double capacity;
    private final double refillPerNano;
    private final LongSupplier nanoTime;
    private double tokens;
    private long lastRefill;

    public TokenBucket(double capacity, double refillPerSecond, LongSupplier nanoTime) {
        this.capacity = capacity;
        this.refillPerNano = refillPerSecond / NANOS_PER_SECOND;
        this.nanoTime = nanoTime;
        this.tokens = capacity;
        this.lastRefill = nanoTime.getAsLong();
    }

    /** 토큰 하나를 쓴다. 쓸 수 있으면 0, 아니면 다음 토큰까지 기다려야 하는 밀리초 */
    public synchronized long tryConsume() {
        long now = nanoTime.getAsLong();
        tokens = Math.min(capacity, tokens + (now - lastRefill) * refillPerNano);
        lastRefill = now;
        if (tokens >= 1) {
            tokens -= 1;
            return 0;
        }
        double nanosToWait = (1 - tokens) / refillPerNano;
        return Math.max(1, (long) Math.ceil(nanosToWait / 1_000_000));
    }
}
