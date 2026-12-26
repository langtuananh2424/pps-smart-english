package com.pps.smartenglish.catalog.steps;

import com.pps.smartenglish.catalog.api.LessonStepsReader;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class LessonStepQueries implements LessonStepsReader {

    private final LessonRepository lessons;
    private final LessonStepRepository steps;
    private final LessonStepStore store;
    private final ObjectStorage storage;

    LessonStepQueries(LessonRepository lessons, LessonStepRepository steps, LessonStepStore store, ObjectStorage storage) {
        this.lessons = lessons;
        this.steps = steps;
        this.store = store;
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
    public Map<Long, String> audioUrls(Collection<Long> mediaIds, Duration ttl) {
        Map<Long, String> urls = new HashMap<>();
        store.audioKeys(mediaIds).forEach((id, key) -> urls.put(id, storage.presignGet(key, ttl)));
        return urls;
    }
}
