package com.pps.smartenglish.pronunciation.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * app.pronunciation.* (D-238): xpPerAttempt = XP mỗi lượt luyện, cố định, không theo điểm, chưa có trần mỗi ngày;
 * attemptsPerMinute = giới hạn kỹ thuật chống spam lượt của một học viên (dùng cho cả lượt lưu điểm và lượt chấm trên máy chủ);
 * passScore (D-240) = điểm phát âm 0..100 từ mức này trở lên thì câu "Đọc to từ" tính là đúng (chủ dự án chọn 80);
 * engine (D-242) = cổng chấm từng âm của speaking engine.
 */
@ConfigurationProperties(prefix = "app.pronunciation")
public record PronunciationProperties(@DefaultValue("1") int xpPerAttempt, @DefaultValue("30") int attemptsPerMinute,
                                      @DefaultValue("80") int passScore, @DefaultValue Engine engine) {

    @ConstructorBinding
    public PronunciationProperties {
        if (xpPerAttempt < 0 || attemptsPerMinute < 1 || passScore < 0 || passScore > 100) {
            throw new IllegalArgumentException("app.pronunciation: xpPerAttempt >= 0, attemptsPerMinute >= 1, 0 <= passScore <= 100");
        }
    }

    /** Cho test và code chỉ cần ba ngưỡng: engine theo mặc định. */
    public PronunciationProperties(int xpPerAttempt, int attemptsPerMinute, int passScore) {
        this(xpPerAttempt, attemptsPerMinute, passScore,
                new Engine("http", "", "", Duration.ofSeconds(3), Duration.ofSeconds(20), 4, 262144));
    }

    /**
     * mode: http (engine thật) hoặc fake (test/local). url, token: như speaking engine (ENGINE_URL, ENGINE_TOKEN), chỉ lấy từ cấu hình.
     * Học viên đứng chờ kết quả nên timeout ngắn hơn hẳn chấm Speaking (chạy nền); engine dùng chung với pps-education nên giới hạn
     * số request đồng thời. maxAudioBytes: một từ tối đa vài giây WAV 16 kHz 16-bit một kênh (3 giây khoảng 96 KB).
     */
    public record Engine(@DefaultValue("http") String mode, @DefaultValue("") String url, @DefaultValue("") String token,
                         @DefaultValue("3s") Duration connectTimeout, @DefaultValue("20s") Duration readTimeout,
                         @DefaultValue("4") int maxConcurrent, @DefaultValue("262144") int maxAudioBytes) {}
}
