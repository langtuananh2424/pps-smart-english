package com.pps.smartenglish.home.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.commerce.api.EnrollmentReader;
import com.pps.smartenglish.exercise.api.AttemptReader;
import com.pps.smartenglish.home.dto.CourseRow;
import com.pps.smartenglish.home.dto.HomeDtos.MyCourse;
import com.pps.smartenglish.lms.api.LessonProgressReader;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** GET /api/me/courses: khóa có enrollment (kể cả hết hạn), khóa học gần nhất đứng đầu = "khóa đang học". */
@Service
public class MyCourseService {

    private static final String ACTIVE = "ACTIVE";
    private static final String TRIAL = "TRIAL";
    private static final String EXPIRED = "EXPIRED";

    private static final long[] ZERO = {0, 0};

    private final EnrollmentReader enrollments;
    private final LessonProgressReader progress;
    private final CourseOutlineReader outlines;
    private final AttemptReader attempts;
    private final Clock clock;

    MyCourseService(EnrollmentReader enrollments, LessonProgressReader progress, CourseOutlineReader outlines,
                    AttemptReader attempts, Clock clock) {
        this.enrollments = enrollments;
        this.progress = progress;
        this.outlines = outlines;
        this.attempts = attempts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MyCourse> list(long userId) {
        Instant now = Instant.now(clock);
        List<CourseRow> rows = new ArrayList<>(enrollments.myCourses(userId).stream()
                .map(c -> new CourseRow(c.courseId(), c.slug(), c.title(), c.targetType(), c.status(), c.expiresAt(), c.bonusOnly(now)))
                .toList());
        progress.trialCourses(userId)
                .forEach(c -> rows.add(new CourseRow(c.courseId(), c.slug(), c.title(), c.targetType())));
        if (rows.isEmpty()) {
            return List.of();
        }
        var ids = rows.stream().map(CourseRow::courseId).toList();
        Map<Long, Instant> last = new HashMap<>(progress.lastActivityByCourse(userId, ids));
        attempts.lastActivityByCourse(userId, ids).forEach((course, at) -> last.merge(course, at, MyCourseService::later));
        Map<Long, Long> total = outlines.visibleLessonCounts(ids);
        Map<Long, Long> completed = progress.completedCountByCourse(userId, ids);
        Map<Long, long[]> answers = new HashMap<>();
        attempts.answerCounts(userId, ids).forEach(r -> {
            long[] sum = answers.computeIfAbsent(r.courseId(), k -> new long[2]);
            sum[0] += r.total();
            sum[1] += r.correct();
        });
        // sort ổn định: hòa (hoặc cùng null) giữ thứ tự id khóa từ truy vấn
        return rows.stream()
                .map(r -> new MyCourse(r.courseId(), r.slug(), r.title(), r.targetType(), statusOf(r, now), r.expiresAt(),
                        last.get(r.courseId()), completed.getOrDefault(r.courseId(), 0L).intValue(),
                        total.getOrDefault(r.courseId(), 0L).intValue(),
                        (int) answers.getOrDefault(r.courseId(), ZERO)[0], (int) answers.getOrDefault(r.courseId(), ZERO)[1], r.bonus()))
                .sorted(Comparator.comparing(MyCourse::lastActivityAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private static String statusOf(CourseRow r, Instant now) {
        if (TRIAL.equals(r.status())) {
            return TRIAL;
        }
        boolean expired = !ACTIVE.equals(r.status()) || (r.expiresAt() != null && !r.expiresAt().isAfter(now));
        return expired ? EXPIRED : ACTIVE;
    }

    private static Instant later(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }
}
