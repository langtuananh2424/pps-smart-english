package com.pps.smartenglish.lms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.catalog.api.AnswerTextMatcher;
import com.pps.smartenglish.catalog.api.LessonStepsReader;
import com.pps.smartenglish.catalog.steps.StepAnswers;
import com.pps.smartenglish.catalog.steps.StepContent;
import com.pps.smartenglish.lms.dto.PlayableLesson;
import com.pps.smartenglish.lms.dto.ProgressResponse;
import com.pps.smartenglish.lms.dto.StepStudyDtos.CheckRequest;
import com.pps.smartenglish.lms.dto.StepStudyDtos.QuestionState;
import com.pps.smartenglish.lms.dto.StepStudyDtos.Step;
import com.pps.smartenglish.lms.dto.StepStudyDtos.StepState;
import com.pps.smartenglish.lms.dto.StepStudyDtos.Steps;
import com.pps.smartenglish.lms.repository.LessonProgressRepository;
import com.pps.smartenglish.lms.repository.LessonStepStateRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-LMS-05: học bài theo bước. Cùng cổng quyền với video (LessonGate); chấm tại chỗ, không trừ lượt, không gọi AI. */
@Service
public class LessonStepStudyService {

    private static final int MAX_TRIES = 100;

    /** Lưu trong answers: {stepId: Saved}. v = contentVersion lúc làm; khác thì bỏ. */
    record Saved(long v, boolean passed, Map<String, Answered> q) {}

    record Answered(int tries, Boolean correct, boolean skipped, JsonNode answer) {}

    private final LessonGate gate;
    private final LessonStepsReader reader;
    private final LessonStepStateRepository states;
    private final LessonProgressRepository progress;
    private final LessonProgressService lessonProgress;
    private final ObjectMapper json;
    private final AnswerTextMatcher matcher;

    LessonStepStudyService(LessonGate gate, LessonStepsReader reader, LessonStepStateRepository states,
                           LessonProgressRepository progress, LessonProgressService lessonProgress, ObjectMapper json, AnswerTextMatcher matcher) {
        this.matcher = matcher;
        this.gate = gate;
        this.reader = reader;
        this.states = states;
        this.progress = progress;
        this.lessonProgress = lessonProgress;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Steps get(long lessonId, Long userId) {
        requireSteps(lessonId, userId);
        var lesson = reader.lesson(lessonId);
        Map<Long, Saved> saved = userId == null ? Map.of() : parse(states.find(userId, lessonId));
        var urls = reader.audioUrls(lesson.steps().stream().flatMap(s -> s.content().audioIds()).distinct().toList(), LessonService.URL_TTL);
        var steps = lesson.steps().stream().map(s -> {
            Saved state = current(saved, s);
            var questions = new LinkedHashMap<String, QuestionState>();
            s.content().questions().forEach(q -> {
                Answered a = state.q().get(q.id());
                if (a != null) {
                    questions.put(q.id(), reveal(q, a));
                }
            });
            return new Step(s.id(), s.type(), s.contentVersion(),
                    s.content().forLearner(urls::get),
                    new StepState(state.passed(), questions));
        }).toList();
        boolean completed = userId != null && progress.findByUserIdAndLessonId(userId, lessonId)
                .map(p -> p.getCompletedAt() != null).orElse(false);
        return new Steps(lessonId, lesson.version(), lesson.estimatedMinutes(), lesson.objective(), completed, steps);
    }

    /** Khách (userId null) chỉ được chấm, không lưu. */
    @Transactional
    public QuestionState check(long lessonId, long stepId, Long userId, CheckRequest req) {
        requireSteps(lessonId, userId);
        var lesson = reader.lesson(lessonId);
        var step = require(lesson.steps(), stepId);
        var question = step.content().questions().stream().filter(q -> q.id().equals(req.questionId())).findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "step_question_not_found"));
        if (!StepAnswers.validAnswer(step.content(), question, req.answer())) {
            throw ApiException.invalid("answer", "step_answer_invalid");
        }
        Boolean correct = question.kind() == StepContent.Kind.PERSONAL ? null : StepAnswers.correct(question, req.answer(), matcher);
        if (userId == null) {
            return reveal(question, new Answered(req.attempt() == null ? 1 : req.attempt(), correct, false, req.answer()));
        }
        lessonProgress.touch(userId, lessonId); // mọi đường ghi khóa lesson_progress trước, state sau
        Map<Long, Saved> saved = parse(states.lock(userId, lessonId));
        Saved state = current(saved, step);
        Answered before = state.q().get(question.id());
        var answered = new Answered(Math.min(MAX_TRIES, (before == null ? 0 : before.tries()) + 1), correct, false, req.answer());
        state.q().put(question.id(), answered);
        saved.put(stepId, state);
        states.save(userId, lessonId, stepId, lesson.version(), write(saved));
        return reveal(question, answered);
    }

    /** Đi qua hoặc bỏ qua một bước: câu chưa trả lời ghi là bỏ qua. */
    @Transactional
    public void pass(long lessonId, long stepId, long userId) {
        requireSteps(lessonId, userId);
        var lesson = reader.lesson(lessonId);
        var step = require(lesson.steps(), stepId);
        lessonProgress.touch(userId, lessonId);
        Map<Long, Saved> saved = parse(states.lock(userId, lessonId));
        Saved state = current(saved, step);
        step.content().questions().forEach(q -> state.q().putIfAbsent(q.id(), new Answered(0, null, true, null)));
        saved.put(stepId, new Saved(step.contentVersion(), true, state.q()));
        states.save(userId, lessonId, stepId, lesson.version(), write(saved));
    }

    /** Máy chủ tự kiểm mọi bước hiện có đã đi qua rồi mới ghi hoàn thành. */
    @Transactional
    public ProgressResponse complete(long lessonId, long userId) {
        requireSteps(lessonId, userId);
        var lesson = reader.lesson(lessonId);
        Map<Long, Saved> saved = parse(states.find(userId, lessonId));
        List<Long> remaining = lesson.steps().stream().filter(s -> !current(saved, s).passed()).map(LessonStepsReader.Step::id)
                .toList();
        if (lesson.steps().isEmpty() || !remaining.isEmpty()) {
            throw ApiException.of(HttpStatus.CONFLICT, "lesson_steps_remaining").details(Map.of("remainingStepIds", remaining));
        }
        return lessonProgress.completeSteps(userId, lessonId);
    }

    private PlayableLesson requireSteps(long lessonId, Long userId) {
        var lesson = gate.require(lessonId, userId);
        if (!lesson.steps()) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "lesson_not_found");
        }
        return lesson;
    }

    private static LessonStepsReader.Step require(List<LessonStepsReader.Step> steps, long stepId) {
        return steps.stream().filter(s -> s.id() == stepId).findFirst()
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "step_not_found"));
    }

    private static Saved current(Map<Long, Saved> saved, LessonStepsReader.Step step) {
        Saved s = saved.get(step.id());
        return s != null && s.v() == step.contentVersion() ? s : new Saved(step.contentVersion(), false, new HashMap<>());
    }

    /** Sai lần 1: gợi ý. Sai lần 2: đáp án và giải thích. */
    private static QuestionState reveal(StepContent.Question q, Answered a) {
        boolean wrong = Boolean.FALSE.equals(a.correct());
        boolean done = Boolean.TRUE.equals(a.correct()) || !a.skipped() && (a.tries() >= 2 || a.correct() == null);
        return new QuestionState(a.tries(), a.correct(), a.skipped(), a.answer(), wrong && a.tries() == 1 ? q.hint() : null,
                wrong && a.tries() >= 2 ? q.answer() : null, done ? q.explanation() : null);
    }

    private Map<Long, Saved> parse(String raw) {
        try {
            return new HashMap<>(json.readValue(raw, new TypeReference<Map<Long, Saved>>() {}));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String write(Map<Long, Saved> saved) {
        try {
            return json.writeValueAsString(saved);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
