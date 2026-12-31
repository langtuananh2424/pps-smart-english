package com.pps.smartenglish.lms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.FlashcardReader.Place;
import com.pps.smartenglish.catalog.api.VocabPracticeMaker;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.AnswerRequest;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.AnswerResponse;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.SessionView;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.Summary;
import com.pps.smartenglish.lms.repository.VocabSessionRepository;
import com.pps.smartenglish.lms.repository.VocabSessionRepository.Row;
import com.pps.smartenglish.lms.service.VocabSessionState.Answered;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.event.VocabPracticeCompleted;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-LMS-08: phiên luyện từ của bộ thẻ. Quyền kiểm ở mọi request. Thứ tự khóa: bộ thẻ (FOR SHARE) rồi tới phiên.
 * Không gọi AI, không trừ lượt, không đổi điều kiện xong unit.
 */
@Service
public class VocabPracticeService {

    /** Đủ để lấy đáp án nhiễu mà không đọc cả Topic lớn. */
    private static final int POOL_LIMIT = 300;

    private final FlashcardAccess access;
    private final FlashcardReader flashcards;
    private final VocabPracticeMaker maker;
    private final VocabSessionRepository sessions;
    private final VocabPracticeViews views;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;
    private final Duration openFor;

    VocabPracticeService(FlashcardAccess access, FlashcardReader flashcards, VocabPracticeMaker maker, VocabSessionRepository sessions,
                         VocabPracticeViews views, ApplicationEventPublisher events, ObjectMapper json, Clock clock,
                         @Value("${app.vocab-practice.open-session-days:7}") int openSessionDays) {
        this.access = access;
        this.flashcards = flashcards;
        this.maker = maker;
        this.sessions = sessions;
        this.views = views;
        this.events = events;
        this.json = json;
        this.clock = clock;
        this.openFor = Duration.ofDays(openSessionDays);
    }

    /** Trả phiên đang mở, chưa có thì tạo. */
    @Transactional
    public SessionView start(long userId, long setId) {
        var place = requireOpen(userId, setId, true);
        Instant now = clock.instant();
        var open = sessions.findOpen(userId, setId);
        if (open.isPresent() && !expired(open.get(), now)) {
            return view(open.get(), place);
        }
        open.ifPresent(row -> sessions.expire(row.id(), now));
        var progress = flashcards.progress(setId, userId);
        if (progress.completedAt() == null) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_practice_not_ready");
        }
        var cards = flashcards.cards(setId);
        if (!maker.enough(cards)) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_practice_too_few");
        }
        var questions = maker.plan(cards, flashcards.neighbourCards(place.set().topicId(), setId, POOL_LIMIT), sessions.stats(userId, setId),
                new HashSet<>(progress.rememberedCardIds()), ThreadLocalRandom.current());
        if (questions.isEmpty()) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_practice_too_few");
        }
        sessions.insertIfNoOpen(userId, setId, VocabSessionState.write(questions, json), now);
        return view(sessions.findOpen(userId, setId).orElseThrow(), place);
    }

    @Transactional(readOnly = true)
    public SessionView get(long userId, long sessionId) {
        var row = sessions.find(sessionId, userId).orElseThrow(VocabPracticeService::missing);
        return view(row, requireOpen(userId, row.setId(), false));
    }

    /** Gửi lại câu đã trả lời thì nhận kết quả đã lưu, không chấm và không cộng lần hai. */
    @Transactional
    public AnswerResponse answer(long userId, long sessionId, AnswerRequest req) {
        long setId = sessions.find(sessionId, userId).orElseThrow(VocabPracticeService::missing).setId();
        requireOpen(userId, setId, true);
        var row = sessions.lock(sessionId, userId).orElseThrow(VocabPracticeService::missing);
        var state = VocabSessionState.read(row, json);
        var question = state.question(req.questionId())
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "vocab_question_not_found"));
        var saved = state.answers.get(question.id());
        if (saved != null) {
            return response(state, question, saved, VocabSessionRepository.DONE.equals(row.status()) ? summary(state, row.first()) : null);
        }
        Instant now = clock.instant();
        if (!VocabSessionRepository.OPEN.equals(row.status()) || expired(row, now)) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_session_expired");
        }

        boolean skipped = Boolean.TRUE.equals(req.skipped());
        if (skipped && !question.kind().media()) {
            throw ApiException.invalid("skipped", "vocab_skip_invalid");
        }
        var answered = skipped ? new Answered(null, true, Set.of())
                : new Answered(req.answer(), false, maker.grade(question, req.answer()));
        state.answers.put(question.id(), answered);
        if (!skipped && question.retryOf() == null) {
            Map<Long, Boolean> results = new HashMap<>();
            question.words().forEach(w -> results.put(w.cardId(), answered.correctCards().contains(w.cardId())));
            sessions.recordCards(userId, results, now);
            addRetries(state, question, results);
        }
        sessions.save(row.id(), VocabSessionState.write(state.questions, json), VocabSessionState.write(state.answers, json));
        return response(state, question, answered, state.finished() ? finish(row, state, now) : null);
    }

    private void addRetries(VocabSessionState state, Question question, Map<Long, Boolean> results) {
        for (var word : question.words()) {
            if (!results.get(word.cardId())) {
                maker.retry(question, word.cardId(), ThreadLocalRandom.current())
                        .ifPresent(q -> state.questions.add(q.numbered(state.questions.size() + 1, question.id())));
            }
        }
    }

    private Summary finish(Row row, VocabSessionState state, Instant now) {
        int correct = state.words(true).size();
        int total = correct + state.words(false).size();
        boolean first = total > 0 && flashcards.markPracticed(row.setId(), row.userId());
        sessions.finish(row.id(), correct, total, first, now);
        if (total > 0) {
            events.publishEvent(new VocabPracticeCompleted(row.userId(), row.setId())); // retention nghe sau commit
        }
        return summary(state, first);
    }

    private static Summary summary(VocabSessionState state, boolean first) {
        int correct = state.words(true).size();
        var wrong = state.words(false);
        return new Summary(correct, correct + wrong.size(), VocabPracticeViews.words(wrong), first);
    }

    private AnswerResponse response(VocabSessionState state, Question question, Answered answered, Summary summary) {
        List<Question> retries = state.retriesOf(question.id());
        return new AnswerResponse(views.result(question, answered), views.questions(retries, state.answers), summary);
    }

    private SessionView view(Row row, Place place) {
        if (VocabSessionRepository.EXPIRED.equals(row.status()) || VocabSessionRepository.OPEN.equals(row.status()) && expired(row, clock.instant())) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_session_expired");
        }
        var state = VocabSessionState.read(row, json);
        return new SessionView(row.id(), row.setId(), place.courseId(), place.set().title(), views.questions(state.questions, state.answers),
                VocabSessionRepository.OPEN.equals(row.status()) ? null : summary(state, row.first()));
    }

    private Place requireOpen(long userId, long setId, boolean lock) {
        var place = access.require(userId, setId, lock);
        if (!place.set().practiceEnabled()) {
            throw ApiException.of(HttpStatus.CONFLICT, "vocab_practice_closed");
        }
        return place;
    }

    private boolean expired(Row row, Instant now) {
        return row.createdAt().plus(openFor).isBefore(now);
    }

    private static ApiException missing() {
        return ApiException.of(HttpStatus.NOT_FOUND, "vocab_session_not_found");
    }
}
