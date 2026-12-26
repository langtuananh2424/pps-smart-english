package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.FlashcardReader.Place;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardAction;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.StudyView;
import com.pps.smartenglish.lms.dto.PlayableLesson;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.event.FlashcardSetCompleted;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-LMS-07: học thẻ từ. Quyền như bài giảng (LessonGate): enrollment hoặc học thử, rồi học tuần tự. */
@Service
public class FlashcardStudyService {

    private final FlashcardReader flashcards;
    private final List<LessonAccessPolicy> policies;
    private final UnitUnlockService unitUnlock;
    private final ApplicationEventPublisher events;

    FlashcardStudyService(FlashcardReader flashcards, List<LessonAccessPolicy> policies, UnitUnlockService unitUnlock,
                          ApplicationEventPublisher events) {
        this.events = events;
        this.flashcards = flashcards;
        this.policies = policies;
        this.unitUnlock = unitUnlock;
    }

    @Transactional(readOnly = true)
    public StudyView view(long userId, long setId) {
        var place = require(userId, setId, false);
        return new StudyView(place.courseId(), place.set(), flashcards.signedCards(setId), flashcards.progress(setId, userId));
    }

    /** Ghi lặp không đổi kết quả. */
    @Transactional
    public Progress record(long userId, long setId, long cardId, CardAction action) {
        boolean flipped = Boolean.TRUE.equals(action.flipped());
        if (!flipped && action.remembered() == null) {
            throw ApiException.invalid("flipped", "required");
        }
        require(userId, setId, true);
        if (!flashcards.containsCard(setId, cardId)) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "flashcard_not_found");
        }
        flashcards.record(setId, userId, cardId, flipped, action.remembered());
        var progress = flashcards.progress(setId, userId);
        if (progress.completedAt() != null) {
            events.publishEvent(new FlashcardSetCompleted(userId, setId)); // lms nghe sau commit
        }
        return progress;
    }

    private Place require(long userId, long setId, boolean lock) {
        var place = flashcards.place(setId, lock)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "flashcard_set_not_found"));
        var probe = new PlayableLesson(null, null, null, null, null, null, place.freeTrial(), place.levelId(),
                place.courseId(), null, null, place.set().topicId(), null, null);
        if (policies.stream().noneMatch(p -> p.allows(userId, probe))) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "lesson_locked");
        }
        unitUnlock.requireUnlocked(userId, place.set().topicId());
        return place;
    }
}
