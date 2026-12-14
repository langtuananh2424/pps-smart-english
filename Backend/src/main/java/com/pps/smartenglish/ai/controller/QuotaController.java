package com.pps.smartenglish.ai.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.ai.service.AiCostEstimator;
import com.pps.smartenglish.ai.service.AiCostEstimator.Estimate;
import com.pps.smartenglish.ai.service.AiQuotaHistoryService;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.ai.service.AiQuotaHistoryService.Entry;
import com.pps.smartenglish.ai.service.AiQuotaService.Overview;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-AI-04: pool mua thêm và lượt định kỳ từng khóa còn hạn. */
@LearnerApi
@RestController
@RequestMapping("/api/me/quota")
class QuotaController {

    private final AiQuotaService quota;
    private final AiQuotaHistoryService history;
    private final AiCostEstimator estimator;

    QuotaController(AiQuotaService quota, AiQuotaHistoryService history, AiCostEstimator estimator) {
        this.quota = quota;
        this.history = history;
        this.estimator = estimator;
    }

    /** HV-AI-02: lần chấm Viết/Nói của một câu trừ bao nhiêu lượt, còn bao nhiêu (nút chấm báo "−N lượt · còn M"). */
    @GetMapping("/estimate")
    Estimate estimate(Authentication auth, @RequestParam String kind, @RequestParam String questionId,
                      @RequestParam(required = false) String attemptId, @RequestParam(required = false) String assignmentId) {
        return estimator.estimate(CurrentUser.id(auth), kind, PathId.parse(questionId, "question_not_found", "Không tìm thấy câu hỏi"),
                optionalId(attemptId, "attemptId"), optionalId(assignmentId, "assignmentId"));
    }

    private static Long optionalId(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long v = Long.parseLong(raw);
            if (v > 0) {
                return v;
            }
        } catch (NumberFormatException ignored) {
            // rơi xuống lỗi chung bên dưới
        }
        throw ApiException.validation(field, "Mã không hợp lệ");
    }

    /** Lịch sử cộng/trừ lượt của chính mình, mới nhất trước, phân trang con trỏ. */
    @GetMapping("/history")
    CursorPage<Entry> history(Authentication auth, @RequestParam(required = false) String limit, @RequestParam(required = false) String cursor) {
        return history.list(CurrentUser.id(auth), limit, cursor);
    }

    @GetMapping
    Overview get(Authentication auth) {
        return quota.overview(CurrentUser.id(auth));
    }
}
