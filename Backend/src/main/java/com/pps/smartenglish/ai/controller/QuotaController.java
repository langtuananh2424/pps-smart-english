package com.pps.smartenglish.ai.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.ai.service.AiQuotaHistoryService;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.ai.service.AiQuotaHistoryService.Entry;
import com.pps.smartenglish.ai.service.AiQuotaService.Overview;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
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

    QuotaController(AiQuotaService quota, AiQuotaHistoryService history) {
        this.quota = quota;
        this.history = history;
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
