package com.pps.smartenglish.exercise.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.exercise.dto.AttemptStarted;
import com.pps.smartenglish.exercise.dto.BankResponse;
import com.pps.smartenglish.exercise.dto.CamDtos.FaqItem;
import com.pps.smartenglish.exercise.service.AttemptService;
import com.pps.smartenglish.exercise.service.BankFaqService;
import com.pps.smartenglish.exercise.service.BankService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.PathId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** FR-EX-01, FR-EX-02: học viên đăng nhập xem đề và bắt đầu làm. */
@LearnerApi
@RestController
@RequestMapping("/api/banks")
class BankController {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final BankService banks;
    private final AttemptService attempts;
    private final BankFaqService faqs;

    BankController(BankService banks, AttemptService attempts, BankFaqService faqs) {
        this.banks = banks;
        this.attempts = attempts;
        this.faqs = faqs;
    }

    /** FR-AI-07: Cam hỏi đáp soạn sẵn. */
    @GetMapping("/{id}/faqs")
    List<FaqItem> faqs(@PathVariable String id, Authentication auth) {
        return faqs.list(bankId(id), CurrentUser.id(auth));
    }

    @GetMapping("/{id}")
    BankResponse get(@PathVariable String id, Authentication auth) {
        return banks.get(bankId(id), CurrentUser.id(auth));
    }

    @PostMapping("/{id}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    AttemptStarted start(@PathVariable String id, @RequestBody(required = false) String body, Authentication auth) {
        // D-155: body của client cũ (kể cả hỏng) bị bỏ qua; D-187: chỉ đọc courseId cho đề luyện tập
        return attempts.start(bankId(id), CurrentUser.id(auth), courseId(body));
    }

    private static Long courseId(String body) {
        JsonNode node;
        try {
            node = body == null || body.isBlank() ? null : JSON.readTree(body).get("courseId");
        } catch (Exception e) {
            return null;
        }
        if (node == null || node.isNull()) return null;
        if (!node.canConvertToLong() || !node.isIntegralNumber()) throw ApiException.validation("courseId", "Mã khóa học không hợp lệ");
        return node.asLong();
    }

    private static Long bankId(String raw) {
        return PathId.parse(raw, "bank_not_found", "Không tìm thấy bộ câu hỏi");
    }
}
