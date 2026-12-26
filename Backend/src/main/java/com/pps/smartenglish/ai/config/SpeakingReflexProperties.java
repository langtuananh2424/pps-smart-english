package com.pps.smartenglish.ai.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình app.speaking-reflex.* (D-183, D-197, D-198, FR-AI-03): bộ luyện phản xạ nói. Mặc định theo đặc tả
 * docs/ba/speaking-reflex-spec.md; mọi con số chỉnh bằng cấu hình, không sửa code.
 * maxRecordings: số bản ghi tối đa mỗi câu mỗi lượt (kể cả bản gửi lại sau khi mất mạng), chặn spam tải lên.
 * fastBelowMs, slowAboveMs: phản xạ nhanh khi dưới ngưỡng đầu, chậm khi trên ngưỡng sau, ở giữa là bình thường (D-183).
 * silentBelowSeconds: bản ghi ngắn hơn mức này (hoặc không có từ nào) thì "không chấm" (D-197 mục 3).
 * deferDelay, deferMax: job chấm bộ chờ job engine của lượt xong, thử lại sau deferDelay; quá deferMax thì chấm với phần đã có.
 */
@ConfigurationProperties(prefix = "app.speaking-reflex")
public record SpeakingReflexProperties(
        @DefaultValue("5") int minQuestions,
        @DefaultValue("10") int maxQuestions,
        @DefaultValue("15") int minSeconds,
        @DefaultValue("30") int maxSeconds,
        @DefaultValue("30") int defaultSeconds,
        @DefaultValue("3") int maxRecordings,
        @DefaultValue("2000") int fastBelowMs,
        @DefaultValue("4000") int slowAboveMs,
        @DefaultValue("1.0") double silentBelowSeconds,
        @DefaultValue("3s") Duration deferDelay,
        @DefaultValue("15m") Duration deferMax,
        @DefaultValue("1500") int meaningMaxTokens) {

    public SpeakingReflexProperties {
        if (minQuestions < 1 || maxQuestions < minQuestions || minSeconds < 5 || maxSeconds < minSeconds
                || defaultSeconds < minSeconds || defaultSeconds > maxSeconds || maxRecordings < 1
                || fastBelowMs < 0 || slowAboveMs < fastBelowMs || silentBelowSeconds < 0
                || deferDelay.isNegative() || deferDelay.isZero() || deferMax.isNegative() || meaningMaxTokens < 200) {
            throw new IllegalArgumentException("Invalid app.speaking-reflex.* settings");
        }
    }

    /** FAST, NORMAL hoặc SLOW theo ngưỡng cấu hình; ms null thì null. */
    public String speedOf(Integer ms) {
        if (ms == null) {
            return null;
        }
        return ms < fastBelowMs ? "FAST" : ms > slowAboveMs ? "SLOW" : "NORMAL";
    }
}
