package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.exercise.service.SubmissionService;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.placement.dto.PlacementDtos.Progress;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepAnswers;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepStarted;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementStepRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Điều phối các phần của lượt (D-263): bắt đầu, nháp, nộp, hoãn Nói, xong Nói, tự nộp. Chỉ phần đang tới lượt nhận thao
 * tác. Thứ tự khóa: lượt rồi điểm; nộp song song chỉ một bên thắng.
 */
@Service
public class PlacementStepService {

    private final PlacementAttemptRepository attempts;
    private final PlacementStepRepository steps;
    private final PlacementAccess access;
    private final PlacementProgress progress;
    private final PlacementStates states;
    private final List<PlacementTimedPart> parts;
    private final QuestionLoader loader;
    private final PlacementContent content;
    private final PlacementGroups groups;
    private final ObjectMapper mapper;
    private final Clock clock;

    PlacementStepService(PlacementAttemptRepository attempts, PlacementStepRepository steps,
                         PlacementAccess access, PlacementProgress progress, PlacementStates states, List<PlacementTimedPart> parts,
                         QuestionLoader loader, PlacementContent content, PlacementGroups groups, ObjectMapper mapper, Clock clock) {
        this.attempts = attempts;
        this.steps = steps;
        this.access = access;
        this.progress = progress;
        this.states = states;
        this.parts = parts;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Gọi lại khi đang làm trả đúng đề và giờ cũ. */
    @Transactional
    public StepStarted start(long id, Long userId, String token, String skill) {
        var a = lock(id, userId, token);
        Instant now = Instant.now(clock);
        var step = currentTimed(a, skill);
        var set = PlacementParts.of(loader.load(a.getBankId()), skill);
        if (step.getStartedAt() == null) {
            if (set.questions().isEmpty()) { // câu vừa bị gỡ hết: chưa tính giờ
                throw ApiException.of(HttpStatus.CONFLICT, "placement_writing_unavailable");
            }
            step.start(now.truncatedTo(ChronoUnit.MICROS)); // khớp độ chính xác của DB: gọi lại trả đúng hạn cũ
            steps.save(step);
        } else if (pastGrace(step, now)) {
            throw timeUp();
        }
        long remaining = PlacementStates.remainingSec(step, now);
        Integer listenLimit = PlacementParts.LISTENING.equals(skill) ? a.getListenLimit() : null; // phần khác có audio kèm thì nghe tự do
        return new StepStarted(skill, step.getDeadlineAt(), remaining, step.getTimeLimitSec(),
                content.questions(set, PlacementGroups.linkTtl(remaining), a.getId()),
                groupsOf(a, set, remaining, listenLimit),
                draftOf(step, set),
                listenLimit);
    }

    /** D-270: không trả lại câu đã bỏ. Bài Viết giữ nguyên để không mất chữ đã gõ. */
    private JsonNode draftOf(PlacementStep step, QuestionSet set) {
        if (step.getDraft() == null) {
            return mapper.createArrayNode();
        }
        return PlacementParts.WRITING.equals(step.getSkill()) ? step.getDraft()
                : SubmissionService.currentDraft(step.getDraft(), set.questions());
    }

    /** Ca có đặt số lần nghe thì link audio chỉ đưa khi bấm phát (PlacementListenService). */
    private List<GroupOut> groupsOf(PlacementAttempt a, QuestionSet set, long remaining, Integer listenLimit) {
        var found = PlacementParts.groups(groups.of(a.getBankId(), remaining), set.questions());
        return listenLimit == null ? found : found.stream().map(GroupOut::withoutAudioUrl).toList();
    }

    /** Phần đang chạy, còn trong giờ. Người gọi đang giữ khóa lượt. */
    PlacementStep requireRunning(PlacementAttempt a, String skill, Instant now) {
        if (!a.isStepped()) {
            throw closed();
        }
        var step = running(a, skill);
        if (pastGrace(step, now)) {
            throw timeUp();
        }
        return step;
    }

    @Transactional
    public Progress saveDraft(long id, Long userId, String token, String skill, StepAnswers req) {
        var a = lock(id, userId, token);
        Instant now = Instant.now(clock);
        var step = running(a, skill);
        if (pastGrace(step, now)) {
            throw timeUp();
        }
        step.saveDraft(part(skill).check(a, step, req.answers()));
        steps.save(step);
        return new Progress(PlacementStates.remainingSec(step, now));
    }

    /** req null hoặc quá ân hạn = nộp theo nháp. */
    @Transactional
    public AttemptState submit(long id, Long userId, String token, String skill, StepAnswers req) {
        var a = lock(id, userId, token);
        Instant now = Instant.now(clock);
        var step = running(a, skill);
        JsonNode given = req == null || pastGrace(step, now) ? null : part(skill).check(a, step, req.answers());
        finish(a, step, given, now);
        return states.of(a, now);
    }

    /** Gọi lại khi đã xong thì không đổi gì. */
    @Transactional
    public AttemptState finishSpeaking(long id, Long userId, String token) {
        var a = lock(id, userId, token);
        Instant now = Instant.now(clock);
        var all = progress.steps(a.getId());
        var speaking = speaking(all);
        if (!speaking.finished()) {
            if (PlacementStage.current(all) != speaking) {
                throw closed();
            }
            speaking.finish(now, null);
            steps.saveAndFlush(speaking);
            progress.advance(a, now);
        }
        return states.of(a, now);
    }

    /** Chuyển Nói xuống cuối. Người đang chấm vẫn giữ bài để lưu được; tới lượt lại mới nhả. */
    @Transactional
    public AttemptState deferSpeaking(long id, Long userId, String token) {
        var a = lock(id, userId, token);
        Instant now = Instant.now(clock);
        var all = progress.steps(a.getId());
        var speaking = speaking(all);
        if (PlacementStage.current(all) != speaking || all.stream().filter(s -> !s.finished()).count() < 2) {
            throw closed();
        }
        speaking.defer(all.getLast().getPosition() + 1);
        steps.saveAndFlush(speaking);
        progress.advance(a, now);
        return states.of(a, now);
    }

    /** Job tự nộp: bỏ qua nếu đã nộp ở nơi khác. */
    @Transactional
    public void autoSubmit(long id) {
        attempts.lockById(id).ifPresent(a -> closeOverdue(a, Instant.now(clock)));
    }

    /** Phần đang chạy đã quá ân hạn thì nộp theo nháp. Người gọi đang giữ khóa lượt. */
    void closeOverdue(PlacementAttempt a, Instant now) {
        var current = PlacementStage.current(progress.steps(a.getId()));
        if (current != null && current.getDeadlineAt() != null && pastGrace(current, now)) {
            finish(a, current, null, now);
        }
    }

    private void finish(PlacementAttempt a, PlacementStep step, JsonNode given, Instant now) {
        part(step.getSkill()).finish(a, step, given, now);
        steps.saveAndFlush(step);
        progress.advance(a, now);
    }

    private PlacementAttempt lock(long id, Long userId, String token) {
        var a = access.lock(id, userId, token);
        if (!a.isStepped()) {
            throw closed();
        }
        return a;
    }

    /** Phần có đồng hồ đang tới lượt. */
    private PlacementStep currentTimed(PlacementAttempt a, String skill) {
        var current = PlacementStage.current(progress.steps(a.getId()));
        if (current == null || !current.getSkill().equals(skill) || PlacementParts.SPEAKING.equals(skill)) {
            throw closed();
        }
        return current;
    }

    private PlacementStep running(PlacementAttempt a, String skill) {
        var step = currentTimed(a, skill);
        if (step.getStartedAt() == null) {
            throw closed();
        }
        return step;
    }

    private static PlacementStep speaking(List<PlacementStep> all) {
        return all.stream().filter(s -> PlacementParts.SPEAKING.equals(s.getSkill())).findFirst().orElseThrow(PlacementStepService::closed);
    }

    private PlacementTimedPart part(String skill) {
        return parts.stream().filter(p -> p.handles(skill)).findFirst().orElseThrow();
    }

    private static boolean pastGrace(PlacementStep step, Instant now) {
        return now.isAfter(step.getDeadlineAt().plus(PlacementSubmitService.GRACE));
    }

    private static ApiException closed() {
        return ApiException.of(HttpStatus.CONFLICT, "placement_step_closed");
    }

    private static ApiException timeUp() {
        return ApiException.of(HttpStatus.CONFLICT, "attempt_time_up");
    }
}
