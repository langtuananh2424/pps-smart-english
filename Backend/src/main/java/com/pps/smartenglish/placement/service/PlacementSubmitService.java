package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.dto.SubmitRequest;
import com.pps.smartenglish.exercise.dto.SubmitRequest.AnswerInput;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.exercise.service.SubmissionService;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementDtos.Progress;
import com.pps.smartenglish.placement.dto.PlacementDtos.Submitted;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lưu nháp, nộp, tự nộp của lượt một đồng hồ và đọc trạng thái mọi lượt (FR-TEST-01/02). Mọi thao tác khóa dòng lượt nên
 * nộp hai lần hay nộp đồng thời với job chỉ một bên có hiệu lực. Quá deadline + ân hạn thì bỏ đáp án gửi lên, chấm theo nháp.
 */
@Service
public class PlacementSubmitService {

    /** Ân hạn cho độ trễ mạng của lần nộp cuối. */
    public static final Duration GRACE = Duration.ofSeconds(30);

    private final PlacementAttemptRepository attempts;
    private final PlacementAccess access;
    private final BankReader banks;
    private final QuestionLoader loader;
    private final PlacementScorer scorer;
    private final PlacementResultService results;
    private final PlacementStates states;
    private final PlacementStepService stepped;
    private final ObjectMapper mapper;
    private final Clock clock;

    PlacementSubmitService(PlacementAttemptRepository attempts, PlacementAccess access, BankReader banks,
                           QuestionLoader loader, PlacementScorer scorer, PlacementResultService results, PlacementStates states,
                           PlacementStepService stepped, ObjectMapper mapper, Clock clock) {
        this.states = states;
        this.stepped = stepped;
        this.attempts = attempts;
        this.access = access;
        this.banks = banks;
        this.loader = loader;
        this.scorer = scorer;
        this.results = results;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public Progress saveDraft(long id, Long userId, String token, SubmitRequest req) {
        var a = access.lock(id, userId, token);
        requireOpen(a);
        Instant now = Instant.now(clock);
        if (pastGrace(a, now)) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_time_up");
        }
        var questions = PlacementParts.auto(loader.load(a.getBankId())).questions();
        a.saveDraft(mapper.valueToTree(loader.dropRemoved(req.answers(), questions)));
        attempts.save(a);
        return new Progress(remainingSec(a, now));
    }

    /** req null (không gửi gì) = nộp theo nháp. */
    @Transactional
    public Submitted submit(long id, Long userId, String token, SubmitRequest req) {
        var a = access.lock(id, userId, token);
        requireOpen(a);
        Instant now = Instant.now(clock);
        finish(a, now, req == null || pastGrace(a, now) ? null : req);
        return new Submitted(true, results.of(a));
    }

    /** Quá hạn cộng ân hạn mà job chưa chạy thì nộp theo nháp ngay tại đây. */
    @Transactional
    public AttemptState state(long id, Long userId, String token) {
        var a = access.lock(id, userId, token);
        Instant now = Instant.now(clock);
        if (a.isStepped()) {
            stepped.closeOverdue(a, now);
        } else if (!a.submitted() && pastGrace(a, now)) {
            finish(a, now, null);
        }
        return states.of(a, now);
    }

    /** Job tự nộp: bỏ qua nếu lượt đã được nộp ở nơi khác. */
    @Transactional
    public void autoSubmit(long id) {
        var a = attempts.lockById(id).orElse(null);
        if (a != null && !a.isStepped() && !a.submitted()) {
            finish(a, Instant.now(clock), null);
        }
    }

    /** req null = chấm theo nháp (bỏ câu không còn trong đề). */
    private void finish(PlacementAttempt a, Instant now, SubmitRequest req) {
        var set = PlacementParts.auto(loader.load(a.getBankId()));
        List<AnswerInput> inputs = req != null ? loader.dropRemoved(req.answers(), set.questions()) : draftOf(a, set.questions().stream().map(Question::getId).collect(Collectors.toSet()));
        var bank = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId());
        var scored = scorer.score(set, SubmissionService.indexAnswers(inputs, set.questions()), a.getBankId(), bank.kind());
        a.submit(now, mapper.valueToTree(inputs), mapper.valueToTree(scored.skills()), scored.overallBand(), scored.overallLevel());
        attempts.save(a);
    }

    private List<AnswerInput> draftOf(PlacementAttempt a, Set<Long> validIds) {
        JsonNode draft = a.getDraftAnswers();
        if (draft == null) {
            return List.of();
        }
        return mapper.convertValue(draft, new TypeReference<List<AnswerInput>>() {}).stream()
                .filter(i -> validIds.contains(i.questionId())).toList();
    }

    /** Lượt theo từng phần không có đồng hồ chung: chỉ nhận qua API từng phần. */
    private static void requireOpen(PlacementAttempt a) {
        if (a.isStepped()) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_step_closed");
        }
        if (a.submitted()) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_already_submitted");
        }
    }

    static boolean pastGrace(PlacementAttempt a, Instant now) {
        return now.isAfter(a.getDeadlineAt().plus(GRACE));
    }

    static long remainingSec(PlacementAttempt a, Instant now) {
        return Math.max(0, Duration.between(now, a.getDeadlineAt()).getSeconds());
    }
}
