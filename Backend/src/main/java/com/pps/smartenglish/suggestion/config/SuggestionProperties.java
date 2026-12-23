package com.pps.smartenglish.suggestion.config;

import com.pps.smartenglish.profile.domain.SelfLevel;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * app.suggestion.*: band quy đổi từ trình độ tự đánh giá (D-56), giới hạn gọi công khai theo IP mỗi giờ, và mức chênh
 * để coi một kỹ năng là yếu: band kỹ năng <= band tổng - weakSkillGap (D-229, mặc định D-247).
 */
@ConfigurationProperties(prefix = "app.suggestion")
public record SuggestionProperties(Map<SelfLevel, BigDecimal> selfLevelBand, @DefaultValue("30") int guestIpLimit,
                                   @DefaultValue("1.0") BigDecimal weakSkillGap) {

    public SuggestionProperties {
        for (SelfLevel level : SelfLevel.values()) {
            if (selfLevelBand == null || selfLevelBand.get(level) == null) {
                throw new IllegalStateException("Missing app.suggestion.self-level-band." + level);
            }
        }
        if (weakSkillGap == null || weakSkillGap.signum() <= 0) {
            throw new IllegalStateException("app.suggestion.weak-skill-gap must be greater than 0");
        }
    }

    public BigDecimal bandOf(SelfLevel level) {
        return selfLevelBand.get(level);
    }
}
