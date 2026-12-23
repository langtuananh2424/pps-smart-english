package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.lms.api.LessonProgressReader;
import com.pps.smartenglish.lms.api.TrialCourse;
import com.pps.smartenglish.lms.domain.LessonProgress;
import com.pps.smartenglish.lms.repository.LessonProgressRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class LessonProgressQueries implements LessonProgressReader {

    private final LessonProgressRepository progress;

    LessonProgressQueries(LessonProgressRepository progress) {
        this.progress = progress;
    }

    @Override
    public Map<Long, Progress> byLesson(long userId, Collection<Long> lessonIds) {
        if (lessonIds.isEmpty()) {
            return Map.of();
        }
        return progress.findByUserIdAndLessonIdIn(userId, lessonIds).stream().collect(Collectors.toMap(
                LessonProgress::getLessonId,
                p -> new Progress(p.getCompletedAt() != null, p.getWatchedSec(), p.getMaxPositionSec(), p.getUpdatedAt())));
    }

    @Override
    public Set<Long> completedBetween(long userId, Collection<Long> lessonIds, Instant from, Instant to) {
        return progress.findByUserIdAndLessonIdInAndCompletedAtGreaterThanEqualAndCompletedAtLessThan(userId, lessonIds, from, to)
                .stream().map(LessonProgress::getLessonId).collect(Collectors.toSet());
    }

    @Override
    public Map<Long, Long> completedCountByCourse(long userId, Collection<Long> courseIds) {
        return progress.countCompletedByCourse(userId, courseIds).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Long) r[1]));
    }

    @Override
    public Map<Long, Instant> lastActivityByCourse(long userId, Collection<Long> courseIds) {
        return progress.lastActivityByCourse(userId, courseIds).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (Instant) r[1]));
    }

    @Override
    public List<TrialCourse> trialCourses(long userId) {
        return progress.trialCourses(userId);
    }
}
