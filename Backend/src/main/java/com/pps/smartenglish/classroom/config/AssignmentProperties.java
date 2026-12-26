package com.pps.smartenglish.classroom.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình app.assignment.* (D-177). videoRetryMax: số lần LÀM LẠI tối đa của bài giao có Video khi lượt nộp chưa đạt
 * (không tính lượt đầu, nên mặc định 3 là tối đa 4 lượt nộp). 0 là không cho làm lại.
 */
@ConfigurationProperties(prefix = "app.assignment")
public record AssignmentProperties(@DefaultValue("3") int videoRetryMax) {

    public AssignmentProperties {
        if (videoRetryMax < 0 || videoRetryMax > 20) {
            throw new IllegalArgumentException("app.assignment.video-retry-max must be within 0..20");
        }
    }
}
