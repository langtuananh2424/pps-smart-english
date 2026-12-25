package com.pps.smartenglish.catalog.steps;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.shared.storage.ObjectStorage;
import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.domain.Lesson;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CmsLessonSteps {
    private static final int MAX_STEPS = 60;
    private static final int MAX_CONTENT_CHARS = 32_768;

    public record StepEdit(Long id, @NotNull(message = "{required}") StepType type,
                           @NotNull(message = "{required}") @Valid StepContent content) {}
    public record Replace(@NotNull(message = "{required}") @PositiveOrZero(message = "{number_min}") Long version,
                          @NotNull(message = "{required}") @Size(max = MAX_STEPS, message = "{list_max}")
                          List<@NotNull(message = "{required}") @Valid StepEdit> steps) {}
    public record StepView(Long id, StepType type, StepContent content, boolean complete) {}
    /** audioUrls: link nghe thử ngắn hạn theo media id. */
    public record View(long version, List<StepView> steps, Map<Long, String> audioUrls) {}

    private final LessonRepository lessons;
    private final LessonStepRepository steps;
    private final StepStrategies strategies;
    private final LessonStepStore store;
    private final ObjectMapper json;
    private final AuditRecorder audit;

    private final ObjectStorage storage;
    private final MediaProperties media;

    CmsLessonSteps(LessonRepository lessons, LessonStepRepository steps, StepStrategies strategies,
                   LessonStepStore store, ObjectMapper json, AuditRecorder audit, ObjectStorage storage, MediaProperties media) {
        this.storage = storage;
        this.media = media;
        this.lessons = lessons;
        this.steps = steps;
        this.strategies = strategies;
        this.store = store;
        this.json = json;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public View get(long lessonId) {
        Lesson lesson = require(lessonId);
        return view(lesson.getStepsVersion(), steps.findByLessonIdOrderBySortOrder(lessonId), true);
    }

    @Transactional
    public View replace(long lessonId, Replace req) {
        store.lockForEdit(lessonId);
        Lesson lesson = require(lessonId);
        if (lesson.getStepsVersion() != req.version()) {
            throw ApiException.of(HttpStatus.CONFLICT, "lesson_steps_conflict");
        }
        var before = steps.findByLessonIdOrderBySortOrder(lessonId);
        Map<Long, LessonStep> byId = new HashMap<>();
        before.forEach(step -> byId.put(step.getId(), step));
        var seen = new HashSet<Long>();
        for (var edit : req.steps()) {
            if (edit.id() != null && (!byId.containsKey(edit.id()) || !seen.add(edit.id()))) {
                throw ApiException.invalid("steps", "lesson_steps_invalid_ids");
            }
            if (json.valueToTree(edit.content()).toString().length() > MAX_CONTENT_CHARS) {
                throw ApiException.invalid("steps", "lesson_step_too_large");
            }
        }
        View previous = view(lesson.getStepsVersion(), before, false);
        long version = store.bumpVersion(lessonId);
        var after = new java.util.ArrayList<LessonStep>();
        for (var edit : req.steps()) {
            int order = after.size();
            LessonStep step = byId.get(edit.id());
            boolean updateMedia = step == null || !step.getContent().equals(edit.content());
            if (step == null) {
                step = steps.save(new LessonStep(lessonId, edit.type(), order, version, edit.content()));
            } else {
                step.reorder(order);
                step.update(edit.type(), edit.content(), version);
            }
            if (updateMedia) {
                store.replaceAudioReferences(step.getId(), edit.content());
            }
            after.add(step);
        }
        if (ContentStatus.PUBLISHED.equals(lesson.getStatus())) {
            requirePublishable(lesson, after);
        }
        steps.deleteAll(before.stream().filter(step -> !seen.contains(step.getId())).toList());
        // audit không giữ link ký
        audit.record("UPDATE", "LESSON_STEPS", lessonId, previous, view(version, after, false));
        return view(version, after, true);
    }

    public void requirePublishable(Lesson lesson) {
        requirePublishable(lesson, steps.findByLessonIdOrderBySortOrder(lesson.getId()));
    }

    private void requirePublishable(Lesson lesson, List<LessonStep> content) {
        var invalid = content.stream().filter(s -> !strategies.complete(s.getType(), s.getContent()))
                .map(LessonStep::getId).toList();
        if (content.isEmpty() || !invalid.isEmpty()) {
            throw ApiException.invalid("steps", "lesson_steps_incomplete").details(Map.of("invalidStepIds", invalid));
        }
        if (lesson.getEstimatedMinutes() == null) {
            throw ApiException.invalid("estimatedMinutes", "lesson_minutes_required");
        }
        if (!StepStrategies.text(lesson.getLearningObjective())) {
            throw ApiException.invalid("learningObjective", "lesson_objective_required");
        }
    }

    private Lesson require(long lessonId) {
        Lesson lesson = lessons.findById(lessonId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "lesson_not_found"));
        if (!lesson.isSteps()) {
            throw ApiException.invalid("presentation", "lesson_not_steps");
        }
        return lesson;
    }

    private View view(long version, List<LessonStep> content, boolean withUrls) {
        Map<Long, String> urls = new HashMap<>();
        if (withUrls) {
            store.audioKeys(content.stream().flatMap(s -> s.getContent().audioIds()).distinct().toList()).forEach((id, key) -> urls.put(id, storage.presignGet(key, media.urlTtl())));
        }
        return new View(version, content.stream().map(s -> new StepView(s.getId(), s.getType(), s.getContent(),
                strategies.complete(s.getType(), s.getContent()))).toList(), urls);
    }
}
