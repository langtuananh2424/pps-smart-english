package com.pps.smartenglish.pronunciation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * app.pronunciation.* (D-238): xpPerAttempt = XP mỗi lượt luyện, cố định, không theo điểm (điểm tính trên máy khách có thể
 * bị giả mạo), chưa có trần mỗi ngày; attemptsPerMinute = giới hạn kỹ thuật chống spam lượt của một học viên.
 */
@ConfigurationProperties(prefix = "app.pronunciation")
public record PronunciationProperties(@DefaultValue("1") int xpPerAttempt, @DefaultValue("30") int attemptsPerMinute) {

    public PronunciationProperties {
        if (xpPerAttempt < 0 || attemptsPerMinute < 1) {
            throw new IllegalArgumentException("app.pronunciation: xpPerAttempt >= 0, attemptsPerMinute >= 1");
        }
    }
}
