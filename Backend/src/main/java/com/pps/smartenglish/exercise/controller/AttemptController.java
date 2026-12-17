package com.pps.smartenglish.exercise.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.exercise.dto.AttemptProgress;
import com.pps.smartenglish.exercise.dto.AttemptResponse;
import com.pps.smartenglish.exercise.dto.AttemptSummary;
import com.pps.smartenglish.exercise.dto.CheckDtos.CheckRequest;
import com.pps.smartenglish.exercise.dto.CheckDtos.CheckResult;
import com.pps.smartenglish.exercise.dto.SubmitRequest;
import com.pps.smartenglish.exercise.service.AttemptCheckService;
import com.pps.smartenglish.exercise.service.AttemptHintService;
import com.pps.smartenglish.exercise.service.ForcedHintService;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedHints;
import com.pps.smartenglish.exercise.service.AttemptService;
import com.pps.smartenglish.exercise.service.AttemptTimerService;
import com.pps.smartenglish.exercise.service.SubmissionService;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import java.util.List;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@LearnerApi
@RestController
class AttemptController {

    private final AttemptService attempts;
    private final SubmissionService submissions;
    private final AttemptTimerService timer;
    private final AttemptCheckService checks;
    private final AttemptHintService hintService;
    private final ForcedHintService forcedHintService;

    AttemptController(AttemptService attempts, SubmissionService submissions, AttemptTimerService timer, AttemptCheckService checks,
                      AttemptHintService hintService, ForcedHintService forcedHintService) {
        this.forcedHintService = forcedHintService;
        this.checks = checks;
        this.hintService = hintService;
        this.attempts = attempts;
        this.submissions = submissions;
        this.timer = timer;
    }

    @PostMapping("/api/attempts/{id}/submit")
    AttemptResponse submit(@PathVariable String id, Authentication auth, @Valid @RequestBody SubmitRequest req) {
        return submissions.submit(CurrentUser.id(auth), attemptId(id), req);
    }

    /** D-150: kiểm tra một câu, trả đúng/sai và số lần còn lại, không trả đáp án. */
    @PostMapping("/api/attempts/{id}/questions/{questionId}/check")
    CheckResult check(@PathVariable String id, @PathVariable String questionId, Authentication auth, @Valid @RequestBody CheckRequest req) {
        return checks.check(CurrentUser.id(auth), attemptId(id), PathId.parse(questionId, "question_not_found", "Không tìm thấy câu hỏi"), req.answer());
    }

    @GetMapping("/api/attempts/{id}")
    AttemptResponse get(@PathVariable String id, Authentication auth) {
        return attempts.get(CurrentUser.id(auth), attemptId(id));
    }

    /** D-151: gợi ý Cam của lượt Luyện tập (bộ IELTS không trả gợi ý ở GET /api/banks/{id}). */
    /** D-222: gợi ý Cam của bài Đọc Luyện ép, không gắn với câu cụ thể. */
    @GetMapping("/api/attempts/{id}/forced-hints")
    ForcedHints forcedHints(@PathVariable String id, Authentication auth) {
        return forcedHintService.of(CurrentUser.id(auth), attemptId(id));
    }

    @GetMapping("/api/attempts/{id}/hints")
    List<AttemptHintService.QuestionHints> hints(@PathVariable String id, Authentication auth) {
        return hintService.of(CurrentUser.id(auth), attemptId(id));
    }

    @GetMapping("/api/attempts/{id}/progress")
    AttemptProgress progress(@PathVariable String id, Authentication auth) {
        return timer.progress(CurrentUser.id(auth), attemptId(id));
    }

    @PostMapping("/api/attempts/{id}/pause")
    AttemptProgress pause(@PathVariable String id, Authentication auth) {
        return timer.pause(CurrentUser.id(auth), attemptId(id));
    }

    @PostMapping("/api/attempts/{id}/resume")
    AttemptProgress resume(@PathVariable String id, Authentication auth) {
        return timer.resume(CurrentUser.id(auth), attemptId(id));
    }

    @PutMapping("/api/attempts/{id}/draft")
    AttemptProgress saveDraft(@PathVariable String id, Authentication auth, @Valid @RequestBody SubmitRequest req) {
        return timer.saveDraft(CurrentUser.id(auth), attemptId(id), req);
    }

    @GetMapping("/api/me/attempts")
    CursorPage<AttemptSummary> mine(Authentication auth, @RequestParam(required = false) String limit,
                                    @RequestParam(required = false) String cursor,
                                    @RequestParam(required = false) String bankId,
                                    @RequestParam(required = false, defaultValue = "false") boolean open) {
        return attempts.mine(CurrentUser.id(auth), parseLimit(limit), cursor, parseBankId(bankId), open);
    }

    private static Long attemptId(String raw) {
        return PathId.parse(raw, "attempt_not_found", "Không tìm thấy lượt làm bài");
    }

    private static Long parseBankId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw);
        } catch (NumberFormatException e) {
            throw ApiException.validation("bankId", "Phải là số nguyên");
        }
    }

    private static Integer parseLimit(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(raw);
        } catch (NumberFormatException e) {
            throw ApiException.validation("limit", "Phải là số nguyên");
        }
    }
}
