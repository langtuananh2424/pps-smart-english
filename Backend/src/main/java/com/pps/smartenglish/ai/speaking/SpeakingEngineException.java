package com.pps.smartenglish.ai.speaking;

import java.time.Duration;

/** Lỗi gọi engine đã phân loại: retryable với timeout, kết nối, 429, 5xx; không retry với 4xx khác. */
public class SpeakingEngineException extends Exception {

    private final boolean retryable;
    private transient Duration deferFor;

    public SpeakingEngineException(boolean retryable, String message, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    /** Chưa gọi được engine (hết chỗ, mạch mở): hoãn job, không tính là lỗi. */
    public static SpeakingEngineException deferred(String message, Duration delay) {
        var e = new SpeakingEngineException(true, message, null);
        e.deferFor = delay;
        return e;
    }

    public boolean isRetryable() { return retryable; }

    /** Null nếu là lỗi thật. */
    public Duration deferFor() { return deferFor; }
}
