package com.pps.smartenglish.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình app.reflex-clip.* (D-248, docs/ba/reflex-clip-spec.md): Clip phản xạ ba bước. Mọi con số chỉnh bằng cấu hình, không sửa code.
 * maxRounds: số vòng viết tối đa; passPct: điểm clip (%) để tính Đạt; minSeconds..maxSeconds, defaultSeconds: giới hạn nói bước 3;
 * maxAnswerChars: độ dài câu trả lời viết; maxRecordings: số bản ghi mỗi câu mỗi lượt (kể cả gửi lại sau lỗi mạng);
 * rehearseVoicedRatio, rehearseSecondsPerWord: bước tập nói đạt khi thời gian có tiếng ≥ tỉ lệ × (số từ × giây mỗi từ), đo trên máy học viên.
 */
@ConfigurationProperties(prefix = "app.reflex-clip")
public record ReflexClipProperties(
        @DefaultValue("20") int maxQuestions,
        @DefaultValue("3") int maxRounds,
        @DefaultValue("70") int passPct,
        @DefaultValue("10") int minSeconds,
        @DefaultValue("60") int maxSeconds,
        @DefaultValue("30") int defaultSeconds,
        @DefaultValue("500") int maxAnswerChars,
        @DefaultValue("3") int maxRecordings,
        @DefaultValue("0.5") double rehearseVoicedRatio,
        @DefaultValue("0.4") double rehearseSecondsPerWord,
        @DefaultValue("2500") int writeMaxTokens,
        @DefaultValue("2500") int speakMaxTokens) {

    public ReflexClipProperties {
        if (maxQuestions < 1 || maxRounds < 1 || passPct < 1 || passPct > 100 || minSeconds < 5 || maxSeconds < minSeconds
                || defaultSeconds < minSeconds || defaultSeconds > maxSeconds || maxAnswerChars < 50 || maxRecordings < 1
                || rehearseVoicedRatio <= 0 || rehearseVoicedRatio > 1 || rehearseSecondsPerWord <= 0
                || writeMaxTokens < 200 || speakMaxTokens < 200) {
            throw new IllegalArgumentException("Invalid app.reflex-clip.* settings");
        }
    }
}
