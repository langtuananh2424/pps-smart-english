package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.catalog.dto.FlashcardDtos.CardInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.GlossarySelection;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.Order;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.PracticeInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.SetInput;
import com.pps.smartenglish.catalog.dto.FlashcardDtos.SetView;
import com.pps.smartenglish.catalog.dto.VocabViewDtos.QuestionView;
import com.pps.smartenglish.catalog.service.CmsFlashcardService;
import com.pps.smartenglish.shared.web.PathId;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** FR-LMS-07: soạn thẻ từ. Quyền cms.content qua /api/admin/cms/** (SecurityConfig); xuất bản ở CmsController. */
@RestController
@RequestMapping("/api/admin/cms")
class CmsFlashcardController {

    private final CmsFlashcardService sets;

    CmsFlashcardController(CmsFlashcardService sets) {
        this.sets = sets;
    }

    @PostMapping("/topics/{id}/flashcard-sets")
    @ResponseStatus(HttpStatus.CREATED)
    SetView create(@PathVariable String id, @RequestBody SetInput input) {
        return sets.create(PathId.parse(id, "topic_not_found"), input);
    }

    @GetMapping("/flashcard-sets/{id}")
    SetView get(@PathVariable String id) {
        return sets.get(set(id));
    }

    @PatchMapping("/flashcard-sets/{id}")
    SetView rename(@PathVariable String id, @RequestBody SetInput input) {
        return sets.rename(set(id), input);
    }

    @DeleteMapping("/flashcard-sets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        sets.delete(set(id));
    }

    @PostMapping("/flashcard-sets/{id}/cards")
    SetView addCard(@PathVariable String id, @RequestBody CardInput input) {
        return sets.addCard(set(id), input);
    }

    @PutMapping("/flashcard-sets/{id}/cards/{cardId}")
    SetView updateCard(@PathVariable String id, @PathVariable String cardId, @RequestBody CardInput input) {
        return sets.updateCard(set(id), card(cardId), input);
    }

    @DeleteMapping("/flashcard-sets/{id}/cards/{cardId}")
    SetView deleteCard(@PathVariable String id, @PathVariable String cardId) {
        return sets.deleteCard(set(id), card(cardId));
    }

    @PutMapping("/flashcard-sets/{id}/order")
    SetView reorder(@PathVariable String id, @RequestBody Order order) {
        return sets.reorder(set(id), order);
    }

    @PostMapping("/flashcard-sets/{id}/glossary")
    SetView copyGlossary(@PathVariable String id, @RequestBody GlossarySelection selection) {
        return sets.copyGlossary(set(id), selection);
    }

    @PutMapping("/flashcard-sets/{id}/practice")
    SetView setPracticeEnabled(@PathVariable String id, @RequestBody PracticeInput input) {
        return sets.setPracticeEnabled(set(id), input.enabled());
    }

    @GetMapping("/flashcard-sets/{id}/practice-preview")
    List<QuestionView> practicePreview(@PathVariable String id) {
        return sets.practicePreview(set(id));
    }

    private static long set(String id) {
        return PathId.parse(id, "flashcard_set_not_found");
    }

    private static long card(String id) {
        return PathId.parse(id, "flashcard_not_found");
    }
}
