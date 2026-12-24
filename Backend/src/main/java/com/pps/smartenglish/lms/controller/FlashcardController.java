package com.pps.smartenglish.lms.controller;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardAction;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Progress;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.StudyView;
import com.pps.smartenglish.lms.service.FlashcardStudyService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.web.PathId;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** FR-LMS-07: học viên xem bộ thẻ và ghi thẻ đã lật, đã nhớ. */
@LearnerApi
@RestController
class FlashcardController {

    private final FlashcardStudyService study;

    FlashcardController(FlashcardStudyService study) {
        this.study = study;
    }

    @GetMapping("/api/me/flashcard-sets/{id}")
    StudyView get(@PathVariable String id, Authentication auth) {
        return study.view(CurrentUser.id(auth), PathId.parse(id, "flashcard_set_not_found"));
    }

    @PutMapping("/api/me/flashcard-sets/{id}/cards/{cardId}")
    Progress record(@PathVariable String id, @PathVariable String cardId, @RequestBody CardAction action, Authentication auth) {
        return study.record(CurrentUser.id(auth), PathId.parse(id, "flashcard_set_not_found"),
                PathId.parse(cardId, "flashcard_not_found"), action);
    }
}
