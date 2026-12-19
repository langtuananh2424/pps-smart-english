package com.pps.smartenglish.pronunciation.controller;

import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptRequest;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptResult;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.WordProgressView;
import com.pps.smartenglish.pronunciation.service.PronunciationService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-AI-05: popup giải nghĩa đọc tiến độ luyện một từ và gửi điểm sau mỗi lượt đọc. */
@LearnerApi
@RestController
@RequestMapping("/api/me/pronunciation")
class PronunciationController {

    private final PronunciationService pronunciation;

    PronunciationController(PronunciationService pronunciation) {
        this.pronunciation = pronunciation;
    }

    @GetMapping("/words/{glossaryId}")
    WordProgressView word(@PathVariable String glossaryId, Authentication auth) {
        return pronunciation.progress(CurrentUser.id(auth), PathId.parse(glossaryId, "glossary_not_found", "Không tìm thấy mục glossary"));
    }

    @PostMapping("/attempts")
    AttemptResult attempt(@Valid @RequestBody AttemptRequest req, Authentication auth) {
        return pronunciation.record(CurrentUser.id(auth), req);
    }
}
