package com.pps.smartenglish.retention.config;

import com.pps.smartenglish.retention.domain.BadgeMetric;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Cấu hình app.retention.* (Q-18, Q-19, Q-20). Con số XP và danh hiệu là cấu hình, không phải hằng số trong code. */
@ConfigurationProperties(prefix = "app.retention")
public record RetentionProperties(
        @DefaultValue("Asia/Ho_Chi_Minh") ZoneId zone,
        @DefaultValue("true") boolean jobsEnabled,
        @DefaultValue Xp xp,
        List<Title> titles,
        @DefaultValue Push push,
        List<Badge> badges,
        @DefaultValue Leaderboard leaderboard) {

    public RetentionProperties {
        badges = badges == null ? List.of() : List.copyOf(badges);
    }

    public record Xp(
            @DefaultValue("10") int lesson,
            @DefaultValue("10") int exercise,
            @DefaultValue("10") int highScore,
            @DefaultValue("80") int highScorePercent,
            @DefaultValue("10") int vocabPractice) {}

    /** Danh hiệu theo ngưỡng XP; sắp tăng dần theo minXp. */
    public record Title(String name, long minXp) {}

    /** HV-GAME-07: huy hiệu đạt khi chỉ số metric của học viên chạm threshold. code là khóa lưu DB, không đổi sau khi phát hành. */
    public record Badge(String code, String name, String description, BadgeMetric metric, long threshold) {}

    /** HV-GAME-08: size là số người đầu bảng trả về (trần để truy vấn và payload không phình theo số học viên). */
    public record Leaderboard(@DefaultValue("50") int size) {}

    /**
     * allowedHosts: host nhận push hợp lệ, server sẽ POST vào endpoint nên phải chặn SSRF; mục bắt đầu bằng "."
     * là hậu tố. vapid*: khóa VAPID, thiếu khóa thì không gửi push (NoopPushSender).
     * connectTimeout, readTimeout: hạn nối và hạn chờ máy chủ push; trần kết nối bằng concurrency.
     */
    public record Push(
            List<String> allowedHosts,
            @DefaultValue("10") int concurrency,
            @DefaultValue("") String vapidPublicKey,
            @DefaultValue("") String vapidPrivateKey,
            @DefaultValue("mailto:no-reply@localhost") String vapidSubject,
            @DefaultValue("3s") Duration connectTimeout,
            @DefaultValue("10s") Duration readTimeout) {

        @ConstructorBinding
        public Push {}

        public Push(List<String> allowedHosts, int concurrency, String vapidPublicKey, String vapidPrivateKey, String vapidSubject) {
            this(allowedHosts, concurrency, vapidPublicKey, vapidPrivateKey, vapidSubject, Duration.ofSeconds(3), Duration.ofSeconds(10));
        }

        public boolean vapidConfigured() {
            return !vapidPublicKey.isBlank() && !vapidPrivateKey.isBlank();
        }
    }
}
