package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.domain.AiPeriod;
import com.pps.smartenglish.ai.domain.AiPeriodUsage;
import com.pps.smartenglish.ai.repository.AiPeriodUsageRepository;
import com.pps.smartenglish.catalog.domain.Course;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Lượt định kỳ theo khóa (D-31, D-47): không có job nạp lại, kỳ mới là dòng usage mới; còn lại = quota hiện tại - used. */
@Component
class PeriodicQuota {

    record CourseUsage(Course course, int used, Instant resetsAt) {
        int remaining() {
            return remainingQuota(course, used);
        }
    }

    private final AiPeriodUsageRepository usage;
    private final Clock clock;
    private final ZoneId zone;

    PeriodicQuota(AiPeriodUsageRepository usage, Clock clock, @Value("${app.ai.quota-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.usage = usage;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    static AiPeriod periodOf(Course c) {
        return AiPeriod.valueOf(c.getAiPeriod());
    }

    /** Ngày đầu kỳ hiện tại của khóa, giờ Việt Nam. */
    LocalDate currentStart(Course c) {
        return periodOf(c).start(LocalDate.ofInstant(Instant.now(clock), zone));
    }

    List<CourseUsage> currentUsages(long userId, List<Course> courses, Instant now) {
        if (courses.isEmpty()) {
            return List.of();
        }

        LocalDate today = LocalDate.ofInstant(now, zone);
        Map<Long, LocalDate> startByCourse = new HashMap<>();
        for (Course course : courses) {
            startByCourse.put(course.getId(), periodOf(course).start(today));
        }

        Map<Long, Integer> usedByCourse = new HashMap<>();
        for (var row : usage.findUsageRows(userId, startByCourse.keySet(), new HashSet<>(startByCourse.values()))) {
            // A course's old period can match another course's current start.
            if (row.getPeriodStart().equals(startByCourse.get(row.getCourseId()))) {
                usedByCourse.put(row.getCourseId(), row.getUsed());
            }
        }

        return courses.stream().map(course -> {
            LocalDate start = startByCourse.get(course.getId());
            Instant reset = periodOf(course).next(start).atStartOfDay(zone).toInstant();
            return new CourseUsage(course, usedByCourse.getOrDefault(course.getId(), 0), reset);
        }).toList();
    }

    private int used(long userId, Course c) {
        return usage.findUsed(userId, c.getId(), currentStart(c)).orElse(0);
    }

    /** Đổi quota giữa kỳ áp dụng ngay: max(0, quota mới - used). */
    int remaining(long userId, Course c) {
        return remainingQuota(c, used(userId, c));
    }

    private static int remainingQuota(Course course, int used) {
        return Math.max(0, course.getAiPeriodQuota() - used);
    }

    /** Trừ n lượt của kỳ start nếu còn đủ. Gọi khi đã khóa dòng user nên tạo dòng usage không bị trùng. */
    boolean take(long userId, Course c, LocalDate start, int n) {
        if (usage.findUsed(userId, c.getId(), start).isEmpty()) {
            usage.save(new AiPeriodUsage(userId, c.getId(), start));
        }
        return usage.take(userId, c.getId(), start, n, c.getAiPeriodQuota()) == 1;
    }

    /** Trả về đúng kỳ đã trừ; kỳ đã qua vẫn ghi giảm used của kỳ cũ. */
    void give(long userId, long courseId, LocalDate start, int n) {
        usage.give(userId, courseId, start, n);
    }
}
