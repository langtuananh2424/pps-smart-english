package com.pps.smartenglish.retention.service.badge;

import com.pps.smartenglish.retention.domain.BadgeMetric;
import java.util.function.LongUnaryOperator;

/** Strategy tính một chỉ số huy hiệu cho một học viên. Thêm loại huy hiệu mới = thêm một nguồn, không sửa BadgeService. */
public interface BadgeMetricSource {

    BadgeMetric metric();

    long value(long userId);

    static BadgeMetricSource of(BadgeMetric metric, LongUnaryOperator fn) {
        return new BadgeMetricSource() {
            @Override
            public BadgeMetric metric() {
                return metric;
            }

            @Override
            public long value(long userId) {
                return fn.applyAsLong(userId);
            }
        };
    }
}
