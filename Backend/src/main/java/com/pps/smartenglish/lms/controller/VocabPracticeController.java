package com.pps.smartenglish.lms.controller;

import com.pps.smartenglish.lms.dto.VocabPracticeDtos.AnswerRequest;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.AnswerResponse;
import com.pps.smartenglish.lms.dto.VocabPracticeDtos.SessionView;
import com.pps.smartenglish.lms.service.VocabPracticeService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.web.PathId;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** FR-LMS-08: học viên luyện các từ của bộ thẻ đã học. */
@LearnerApi
@RestController
class VocabPracticeController {

    private final VocabPracticeService practice;

    VocabPracticeController(VocabPracticeService practice) {
        this.practice = practice;
    }

    @PostMapping("/api/me/flashcard-sets/{id}/practice")
    SessionView start(@PathVariable String id, Authentication auth) {
        return practice.start(CurrentUser.id(auth), PathId.parse(id, "flashcard_set_not_found"));
    }

    @GetMapping("/api/me/vocab-practices/{id}")
    SessionView get(@PathVariable String id, Authentication auth) {
        return practice.get(CurrentUser.id(auth), PathId.parse(id, "vocab_session_not_found"));
    }

    @PostMapping("/api/me/vocab-practices/{id}/answers")
    AnswerResponse answer(@PathVariable String id, @RequestBody AnswerRequest request, Authentication auth) {
        return practice.answer(CurrentUser.id(auth), PathId.parse(id, "vocab_session_not_found"), request);
    }
}
