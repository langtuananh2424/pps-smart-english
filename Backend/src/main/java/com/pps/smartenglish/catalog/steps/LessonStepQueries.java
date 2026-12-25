package com.pps.smartenglish.catalog.steps;

import com.pps.smartenglish.catalog.api.LessonStepsReader;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class LessonStepQueries implements LessonStepsReader {

    private final LessonRepository lessons;
    private final LessonStepRepository steps;
    private final JdbcTemplate jdbc;
    private final ObjectStorage storage;

    LessonStepQueries(LessonRepository lessons, LessonStepRepository steps, JdbcTemplate jdbc, ObjectStorage storage) {
        this.lessons = lessons;
        this.steps = steps;
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @Override
    public Lesson lesson(long lessonId) {
        var l = lessons.findById(lessonId).orElseThrow();
        return new Lesson(l.getStepsVersion(), l.getEstimatedMinutes(), l.getLearningObjective(),
                steps.findByLessonIdOrderBySortOrder(lessonId).stream()
                        .map(s -> new Step(s.getId(), s.getType(), s.getContentVersion(), s.getContent())).toList());
    }

    @Override
    public String audioUrl(long mediaId, Duration ttl) {
        return jdbc.queryForList("select storage_key from media_assets where id = ? and kind = 'AUDIO' and status = 'READY'",
                String.class, mediaId).stream().findFirst().map(key -> storage.presignGet(key, ttl)).orElse(null);
    }
}
