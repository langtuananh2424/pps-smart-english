package com.pps.smartenglish.retention.dto;

import com.pps.smartenglish.retention.domain.BadgeMetric;
import java.time.Instant;
import java.util.List;

/** HV-GAME-07: danh sách huy hiệu của tôi. */
public final class BadgeDtos {

    private BadgeDtos() {}

    /**
     * Một huy hiệu trong danh mục. description là cách đạt (hiện cả khi chưa đạt); progress đã chặn ở threshold.
     * seen false: vừa đạt, chưa xem hộp chúc mừng.
     */
    public record BadgeView(String code, String name, String description, BadgeMetric metric, long threshold,
                            long progress, boolean earned, Instant earnedAt, boolean seen) {}

    public record BadgesResponse(List<BadgeView> badges, int earnedCount) {}
}
