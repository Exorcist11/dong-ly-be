package com.dongly.common.ratelimit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class FixedWindowRateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(10);

    private final MutableClock clock = new MutableClock();
    private final FixedWindowRateLimiter limiter = new FixedWindowRateLimiter(clock);

    @Test
    @DisplayName("Chặn khi vượt giới hạn, tách riêng từng khóa và mở lại khi hết cửa sổ")
    void limitsPerKeyAndResetsAfterWindow() {
        assertThat(limiter.tryAcquire("ip1", 2, WINDOW)).isTrue();
        assertThat(limiter.tryAcquire("ip1", 2, WINDOW)).isTrue();
        assertThat(limiter.tryAcquire("ip1", 2, WINDOW)).isFalse();
        assertThat(limiter.tryAcquire("ip2", 2, WINDOW)).isTrue();

        clock.now = clock.now.plus(WINDOW);
        assertThat(limiter.tryAcquire("ip1", 2, WINDOW)).isTrue();
    }

    @Test
    @DisplayName("Kiểm tra hết lượt không làm tăng bộ đếm")
    void isExhausted_doesNotConsume() {
        assertThat(limiter.isExhausted("ip1", 1)).isFalse();
        assertThat(limiter.isExhausted("ip1", 1)).isFalse();
        limiter.tryAcquire("ip1", 1, WINDOW);
        assertThat(limiter.isExhausted("ip1", 1)).isTrue();

        clock.now = clock.now.plus(WINDOW);
        assertThat(limiter.isExhausted("ip1", 1)).isFalse();
    }

    @Test
    @DisplayName("Đầy bộ nhớ: từ chối khóa mới cho đến khi các cửa sổ cũ hết hạn")
    void boundsTrackedKeys() {
        for (int i = 0; i < FixedWindowRateLimiter.MAX_TRACKED_KEYS; i++) {
            limiter.tryAcquire("k" + i, 1, WINDOW);
        }
        assertThat(limiter.tryAcquire("moi", 1, WINDOW)).isFalse();

        clock.now = clock.now.plus(WINDOW);
        assertThat(limiter.tryAcquire("moi", 1, WINDOW)).isTrue();
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
