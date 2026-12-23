package com.pps.smartenglish.retention.service.badge;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.config.RetentionProperties.Badge;
import com.pps.smartenglish.retention.domain.BadgeMetric;
import com.pps.smartenglish.retention.domain.EarnedBadge;
import com.pps.smartenglish.retention.dto.BadgeDtos.BadgeView;
import com.pps.smartenglish.retention.dto.BadgeDtos.BadgesResponse;
import com.pps.smartenglish.retention.repository.BadgeRepository;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * HV-GAME-07: xét và liệt kê huy hiệu. Xét sau mỗi bài giảng hoặc lượt nộp (RetentionListener) và cả khi mở danh sách,
 * nên tiến độ học từ trước khi có tính năng này cũng được ghi nhận. Huy hiệu đã đạt không bao giờ bị thu lại.
 */
@Service
public class BadgeService {

    private final BadgeRepository badges;
    private final Map<BadgeMetric, BadgeMetricSource> sources;
    private final List<Badge> catalog;

    BadgeService(BadgeRepository badges, List<BadgeMetricSource> sources, RetentionProperties props) {
        this.badges = badges;
        this.sources = new EnumMap<>(BadgeMetric.class);
        sources.forEach(s -> this.sources.put(s.metric(), s));
        this.catalog = props.badges();
        validate(catalog, this.sources);
    }

    /** Cấu hình sai thì app không khởi động, thay vì âm thầm không trao huy hiệu. */
    private static void validate(List<Badge> catalog, Map<BadgeMetric, BadgeMetricSource> sources) {
        Set<String> codes = new HashSet<>();
        for (Badge b : catalog) {
            if (b.code() == null || b.code().isBlank() || b.code().length() > 40 || !codes.add(b.code())) {
                throw new IllegalStateException("app.retention.badges: badge code is empty, longer than 40 characters or duplicated: " + b.code());
            }
            if (b.metric() == null || !sources.containsKey(b.metric()) || b.threshold() <= 0) {
                throw new IllegalStateException("app.retention.badges: invalid metric or threshold at " + b.code());
            }
        }
    }

    /** Trao các huy hiệu vừa đủ điều kiện; trả mã huy hiệu mới đạt. Transaction riêng như StreakService. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<String> evaluate(long userId) {
        Set<String> earned = badges.findEarned(userId).stream().map(EarnedBadge::code).collect(Collectors.toSet());
        return awardReached(userId, earned, metrics(userId, earned));
    }

    @Transactional
    public BadgesResponse list(long userId) {
        Map<String, EarnedBadge> earned = byCode(badges.findEarned(userId));
        Map<BadgeMetric, Long> values = metrics(userId, Set.of()); // cả chỉ số của huy hiệu đã đạt, để vẽ thanh tiến độ
        if (!awardReached(userId, earned.keySet(), values).isEmpty()) {
            earned = byCode(badges.findEarned(userId));
        }
        List<BadgeView> views = new ArrayList<>(catalog.size());
        for (Badge b : catalog) {
            EarnedBadge e = earned.get(b.code());
            long progress = Math.min(values.getOrDefault(b.metric(), 0L), b.threshold());
            views.add(new BadgeView(b.code(), b.name(), b.description(), b.metric(), b.threshold(),
                    e != null ? b.threshold() : progress, e != null, e == null ? null : e.earnedAt(),
                    e != null && e.seenAt() != null));
        }
        return new BadgesResponse(views, (int) views.stream().filter(BadgeView::earned).count());
    }

    @Transactional
    public void markSeen(long userId) {
        badges.markSeen(userId);
    }

    /** Chỉ tính chỉ số còn huy hiệu chưa đạt (trừ khi skip rỗng), mỗi chỉ số một lần. */
    private Map<BadgeMetric, Long> metrics(long userId, Set<String> skip) {
        Map<BadgeMetric, Long> values = new EnumMap<>(BadgeMetric.class);
        for (Badge b : catalog) {
            if (!skip.contains(b.code())) {
                values.computeIfAbsent(b.metric(), m -> sources.get(m).value(userId));
            }
        }
        return values;
    }

    private List<String> awardReached(long userId, Set<String> earned, Map<BadgeMetric, Long> values) {
        List<String> awarded = new ArrayList<>();
        for (Badge b : catalog) {
            Long v = values.get(b.metric());
            if (!earned.contains(b.code()) && v != null && v >= b.threshold() && badges.award(userId, b.code()) == 1) {
                awarded.add(b.code());
            }
        }
        return awarded;
    }

    private static Map<String, EarnedBadge> byCode(List<EarnedBadge> rows) {
        return rows.stream().collect(Collectors.toMap(EarnedBadge::code, Function.identity()));
    }
}
