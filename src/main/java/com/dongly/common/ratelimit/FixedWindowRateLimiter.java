package com.dongly.common.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Bộ đếm theo cửa sổ thời gian cố định, lưu trong bộ nhớ của tiến trình.
 * Chỉ chính xác khi chạy một instance; khi mở rộng nhiều instance cần chuyển sang kho dùng chung.
 */
public class FixedWindowRateLimiter {

    static final int MAX_TRACKED_KEYS = 20_000;

    private record Window(long endsAtMillis, int count) {
    }

    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public FixedWindowRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Kiểm tra khóa đã dùng hết giới hạn trong cửa sổ hiện tại chưa, không ghi nhận thêm lượt nào. */
    public boolean isExhausted(String key, int limit) {
        Window current = windows.get(key);
        return current != null && current.endsAtMillis() > clock.millis() && current.count() >= limit;
    }

    /** Ghi nhận một lượt gọi, trả về false nếu đã vượt giới hạn trong cửa sổ hiện tại. */
    public boolean tryAcquire(String key, int limit, Duration window) {
        long now = clock.millis();
        if (windows.size() >= MAX_TRACKED_KEYS) {
            windows.values().removeIf(w -> w.endsAtMillis() <= now);
            // Vẫn đầy nghĩa là đang bị dội từ rất nhiều IP: từ chối khóa mới để không phình bộ nhớ
            if (windows.size() >= MAX_TRACKED_KEYS && !windows.containsKey(key)) {
                return false;
            }
        }
        Window updated = windows.compute(key, (k, current) ->
                current == null || current.endsAtMillis() <= now
                        ? new Window(now + window.toMillis(), 1)
                        : new Window(current.endsAtMillis(), Math.min(current.count() + 1, limit + 1)));
        return updated.count() <= limit;
    }
}
