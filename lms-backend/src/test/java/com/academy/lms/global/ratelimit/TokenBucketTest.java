package com.academy.lms.global.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TokenBucketTest {

    private static final long SECOND = 1_000_000_000L;

    @Test
    void allowsBurstThenRefillsOverTime() {
        AtomicLong clock = new AtomicLong();
        TokenBucket bucket = new TokenBucket(3, 2, clock::get);

        // 처음에는 capacity(3)만큼 연속 허용
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isZero();

        // 네 번째는 거절되고, 초당 2개씩 차므로 약 500ms 기다려야 한다
        assertThat(bucket.tryConsume()).isBetween(499L, 501L);

        clock.addAndGet(SECOND / 2);
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isPositive();
    }

    @Test
    void neverExceedsCapacityAfterLongIdle() {
        AtomicLong clock = new AtomicLong();
        TokenBucket bucket = new TokenBucket(2, 10, clock::get);
        clock.addAndGet(60 * SECOND);

        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isZero();
        assertThat(bucket.tryConsume()).isPositive();
    }

    /** 학생이 초당 2번 새로고침하는 속도는 기본 설정(30개, 초당 10개)에서 한 번도 막히지 않는다 */
    @Test
    void twoRefreshesPerSecondAreNeverLimited() {
        AtomicLong clock = new AtomicLong();
        TokenBucket bucket = new TokenBucket(30, 10, clock::get);
        for (int i = 0; i < 600; i++) {
            assertThat(bucket.tryConsume()).isZero();
            clock.addAndGet(SECOND / 2);
        }
    }
}
