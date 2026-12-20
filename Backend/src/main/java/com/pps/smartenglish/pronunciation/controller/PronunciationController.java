package com.pps.smartenglish.pronunciation.controller;

import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptRequest;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.AttemptResult;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.WordProgressView;
import com.pps.smartenglish.pronunciation.dto.PronunciationDtos.WordScore;
import com.pps.smartenglish.pronunciation.service.PronunciationService;
import com.pps.smartenglish.pronunciation.service.WordScoringService;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** FR-AI-05: popup giải nghĩa đọc tiến độ luyện một từ và gửi điểm sau mỗi lượt đọc; D-242: chấm một lượt đọc trên máy chủ. */
@LearnerApi
@RestController
@RequestMapping("/api/me/pronunciation")
class PronunciationController {

    private final PronunciationService pronunciation;
    private final WordScoringService scoring;

    PronunciationController(PronunciationService pronunciation, WordScoringService scoring) {
        this.pronunciation = pronunciation;
        this.scoring = scoring;
    }

    @GetMapping("/words/{glossaryId}")
    WordProgressView word(@PathVariable String glossaryId, Authentication auth) {
        return pronunciation.progress(CurrentUser.id(auth), PathId.parse(glossaryId, "glossary_not_found", "Không tìm thấy mục glossary"));
    }

    @PostMapping("/attempts")
    AttemptResult attempt(@Valid @RequestBody AttemptRequest req, Authentication auth) {
        return pronunciation.record(CurrentUser.id(auth), req);
    }

    /**
     * Học viên gửi đoạn đọc một từ (WAV) và chuỗi âm đích của từ đó; trả điểm từ và từng âm. Header Server-Timing cho thấy thời gian
     * engine và cả lượt ngay trong DevTools của trình duyệt (chủ dự án muốn xem tốc độ trên staging).
     */
    @PostMapping(path = "/score", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<WordScore> score(@RequestPart("audio") MultipartFile audio, @RequestParam("phones") String phones, Authentication auth) {
        byte[] wav;
        try {
            wav = audio.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "audio_invalid", "Không đọc được âm thanh");
        }
        WordScore r = scoring.score(CurrentUser.id(auth), wav, phones);
        return ResponseEntity.ok().header("Server-Timing", "engine;dur=" + r.engineMs() + ", total;dur=" + r.totalMs()).body(r);
    }
}
