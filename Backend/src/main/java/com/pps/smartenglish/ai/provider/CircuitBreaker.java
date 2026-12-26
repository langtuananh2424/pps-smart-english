package com.pps.smartenglish.ai.provider;

import java.time.Duration;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Ngắt mạch cho một đối tác (system-design: xử lý sự cố). Đủ số lỗi tạm thời liên tiếp thì mở; hết thời gian mở cho đúng một
 * lời gọi thử. Người gọi được phép gọi (tryAcquire rỗng) bắt buộc phải record kết quả, nếu không lời gọi thử treo mãi.
 */
public final class CircuitBreaker {

    private final int threshold;
    private final long openNanos;
    private final LongSupplier nanos;
    private int failures;
    private long openUntil;
    private boolean probing;

    public CircuitBreaker(int threshold, Duration open) {
        this(threshold, open, System::nanoTime);
    }

    CircuitBreaker(int threshold, Duration open, LongSupplier nanos) {
        this.threshold = Math.max(1, threshold);
        this.openNanos = open.toNanos();
        this.nanos = nanos;
    }

    /** Chỉ đọc, không chiếm lượt thử: rỗng nghĩa là lúc này gọi được. */
    public synchronized Optional<Duration> openFor() {
        if (failures < threshold) {
            return Optional.empty();
        }
        long left = openUntil - nanos.getAsLong();
        if (left > 0) {
            return Optional.of(Duration.ofNanos(Math.max(left, 1_000_000_000L)));
        }
        return probing ? Optional.of(Duration.ofSeconds(5)) : Optional.empty(); // chờ lời gọi thử có kết quả
    }

    /** Rỗng: được gọi. Có giá trị: mạch đang mở, nên đợi chừng đó. */
    public synchronized Optional<Duration> tryAcquire() {
        var open = openFor();
        if (open.isEmpty() && failures >= threshold) {
            probing = true;
        }
        return open;
    }

    /** healthy: đối tác có trả lời đàng hoàng (kể cả từ chối 4xx khác 408/429). */
    public synchronized void record(boolean healthy) {
        probing = false;
        if (healthy) {
            failures = 0;
        } else if (++failures >= threshold) {
            failures = threshold;
            openUntil = nanos.getAsLong() + openNanos;
        }
    }
}
