package com.pps.smartenglish.lms.service;

import com.pps.smartenglish.catalog.api.FlashcardReader;
import com.pps.smartenglish.catalog.api.FlashcardReader.Place;
import com.pps.smartenglish.lms.dto.PlayableLesson;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Cổng quyền chung của thẻ từ và bài luyện: như bài giảng (enrollment hoặc học thử), rồi học tuần tự. */
@Component
class FlashcardAccess {

    private final FlashcardReader flashcards;
    private final List<LessonAccessPolicy> policies;
    private final UnitUnlockService unitUnlock;

    FlashcardAccess(FlashcardReader flashcards, List<LessonAccessPolicy> policies, UnitUnlockService unitUnlock) {
        this.flashcards = flashcards;
        this.policies = policies;
        this.unitUnlock = unitUnlock;
    }

    /** lock: giữ bộ thẻ không đổi tới hết transaction ghi. */
    Place require(long userId, long setId, boolean lock) {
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
