package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.VocabPracticeMaker;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardAction;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Practice;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.StudyView;
import com.pps.smartenglish.lms.repository.VocabSessionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.event.FlashcardSetCompleted;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-LMS-07: học thẻ từ. Quyền như bài giảng (LessonGate): enrollment hoặc học thử, rồi học tuần tự. */
@Service
public class FlashcardStudyService {

    private final FlashcardReader flashcards;
    private final FlashcardAccess access;
    private final VocabPracticeMaker maker;
    private final VocabSessionRepository sessions;
    private final ApplicationEventPublisher events;

    FlashcardStudyService(FlashcardReader flashcards, FlashcardAccess access, VocabPracticeMaker maker, VocabSessionRepository sessions,
                          ApplicationEventPublisher events) {
        this.events = events;
        this.flashcards = flashcards;
        this.access = access;
        this.maker = maker;
        this.sessions = sessions;
    }

    @Transactional(readOnly = true)
    public StudyView view(long userId, long setId) {
        var place = access.require(userId, setId, false);
        var cards = flashcards.signedCards(setId);
        var progress = flashcards.progress(setId, userId);
        boolean open = place.set().practiceEnabled() && sessions.hasOpen(userId, setId);
        boolean available = open || place.set().practiceEnabled() && progress.completedAt() != null && maker.enough(cards);
        return new StudyView(place.courseId(), place.set(), cards, progress, new Practice(available, open));
    }

    /** Ghi lặp không đổi kết quả. */
    @Transactional
    public Progress record(long userId, long setId, long cardId, CardAction action) {
        boolean flipped = Boolean.TRUE.equals(action.flipped());
        if (!flipped && action.remembered() == null) {
            throw ApiException.invalid("flipped", "required");
        }
        access.require(userId, setId, true);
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
}
