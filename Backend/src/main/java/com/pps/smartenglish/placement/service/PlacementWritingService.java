package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.PlacementDtos.AttemptState;
import com.pps.smartenglish.placement.dto.PlacementDtos.Progress;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingAnswer;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingAnswers;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingStarted;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.placement.repository.PlacementSessionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Phần Viết (15.4, 17): bắt đầu lúc nào cũng được sau phần tự chấm, lưu nháp, nộp và tự nộp; cùng khóa dòng và ân hạn với phần tự chấm. */
@Service
public class PlacementWritingService {

    private final PlacementAttemptRepository attempts;
    private final PlacementManualGradeRepository grades;
    private final PlacementSessionRepository sessions;
    private final PlacementAccess access;
    private final PlacementStates states;
    private final QuestionLoader loader;
    private final PlacementContent content;
    private final PlacementGroups groups;
    private final ObjectMapper mapper;
    private final Clock clock;

    PlacementWritingService(PlacementAttemptRepository attempts, PlacementManualGradeRepository grades,
                            PlacementSessionRepository sessions, PlacementAccess access, PlacementStates states, QuestionLoader loader, PlacementContent content, PlacementGroups groups,
                            ObjectMapper mapper, Clock clock) {
        this.attempts = attempts;
        this.grades = grades;
        this.sessions = sessions;
        this.access = access;
        this.states = states;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Gọi lại khi đang viết trả đúng đề và giờ cũ. */
    @Transactional
    public WritingStarted start(long id, Long userId, String token) {
        var a = access.lock(id, userId, token);
        Instant now = Instant.now(clock);
        var stage = states.at(a, now).stage();
        var set = PlacementParts.writing(loader.load(a.getBankId()));
        if (stage == PlacementStage.READY) {
            if (set.questions().isEmpty()) { // câu Viết vừa bị gỡ hết: chưa tính giờ
                throw ApiException.of(HttpStatus.CONFLICT, "placement_writing_unavailable");
            }
            a.startWriting(now.truncatedTo(ChronoUnit.MICROS)); // khớp độ chính xác của DB: gọi lại trả đúng hạn cũ
            attempts.save(a);
        } else if (stage != PlacementStage.WRITING || pastGrace(a, now)) {
            throw closed();
        }
        long remaining = remainingSec(a, now);
        return new WritingStarted(a.getWritingDeadlineAt(), remaining, a.getWritingTimeLimitSec(),
                content.questions(set, PlacementGroups.linkTtl(remaining), a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), remaining), set.questions()), answers(a.getWritingDraft()));
    }

    @Transactional
    public Progress saveDraft(long id, Long userId, String token, WritingAnswers req) {
        var a = access.lock(id, userId, token);
        requireWriting(a);
        Instant now = Instant.now(clock);
        if (pastGrace(a, now)) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_time_up");
        }
        a.saveWritingDraft(mapper.valueToTree(checked(req, a)));
        attempts.save(a);
        return new Progress(remainingSec(a, now));
    }

    /** req null hoặc quá ân hạn = nộp theo nháp. */
    @Transactional
    public AttemptState submit(long id, Long userId, String token, WritingAnswers req) {
        var a = access.lock(id, userId, token);
        requireWriting(a);
        Instant now = Instant.now(clock);
        finish(a, now, req == null || pastGrace(a, now) ? null : checked(req, a));
        return states.of(a, now);
    }

    /** Job tự nộp: bỏ qua nếu đã nộp ở nơi khác. */
    @Transactional
    public void autoSubmit(long id) {
        var a = attempts.lockById(id).orElse(null);
        if (a != null && a.getWritingStartedAt() != null && a.getWritingSubmittedAt() == null) {
            finish(a, Instant.now(clock), null);
        }
    }

    /** Người gọi đang giữ khóa lượt. */
    void closeIfOverdue(PlacementAttempt a, Instant now) {
        if (a.getWritingStartedAt() != null && a.getWritingSubmittedAt() == null && pastGrace(a, now)) {
            finish(a, now, null);
        }
    }

    private void finish(PlacementAttempt a, Instant now, List<WritingAnswer> given) {
        var inputs = given == null ? answers(a.getWritingDraft()) : given;
        a.submitWriting(now, mapper.valueToTree(inputs));
        // ca giữ từ trước dành cho Nói; hết hạn vào hoặc bị hủy thì nhả chỗ
        if (a.getSessionId() != null && sessions.findById(a.getSessionId()).filter(s -> !s.selectable(now)).isPresent()) {
            a.releaseSession();
        }
        attempts.save(a);
        grades.save(new PlacementManualGrade(a.getId(), PlacementManualGrade.WRITING));
        if (a.hasSpeaking()) {
            grades.save(new PlacementManualGrade(a.getId(), PlacementManualGrade.SPEAKING));
        }
    }

    /** Câu bị gỡ khỏi đề trong lúc đang thi vẫn được nhận, để bài đã viết không mất; chỉ chặn câu của phần khác. */
    private List<WritingAnswer> checked(WritingAnswers req, PlacementAttempt a) {
        var ids = req.answers().stream().map(WritingAnswer::questionId).toList();
        Set<Long> other = loader.loadForHistory(a.getBankId(), ids).questions().stream()
                .filter(q -> !PlacementParts.WRITING.equals(q.getSkill())).map(Question::getId).collect(Collectors.toSet());
        var seen = new HashSet<Long>();
        return req.answers().stream().map(i -> {
            if (other.contains(i.questionId()) || !seen.add(i.questionId())) {
                throw ApiException.invalid("answers", "placement_writing_question_invalid");
            }
            return new WritingAnswer(i.questionId(), i.text().replace("\u0000", "")); // jsonb không nhận NUL
        }).toList();
    }

    private List<WritingAnswer> answers(JsonNode stored) {
        return stored == null ? List.of() : mapper.convertValue(stored, new TypeReference<List<WritingAnswer>>() {});
    }

    private void requireWriting(PlacementAttempt a) {
        if (a.getWritingStartedAt() == null) {
            throw closed();
        }
        if (a.getWritingSubmittedAt() != null) {
            throw ApiException.of(HttpStatus.CONFLICT, "attempt_already_submitted");
        }
    }

    private static ApiException closed() {
        return ApiException.of(HttpStatus.CONFLICT, "placement_writing_closed");
    }

    private static boolean pastGrace(PlacementAttempt a, Instant now) {
        return now.isAfter(a.getWritingDeadlineAt().plus(PlacementSubmitService.GRACE));
    }

    static long remainingSec(PlacementAttempt a, Instant now) {
        return Math.max(0, Duration.between(now, a.getWritingDeadlineAt()).getSeconds());
    }
}
