package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/**
 * D-240: dạng chấm trên máy khách (Đọc to từ) chỉ ở bộ luyện tập. Bộ chế độ thi và đề đầu vào quyết định band, trình độ, đạt khóa
 * nên không nhận điểm mà học viên tự gửi lên được. Kiểm ở hai phía: thêm câu vào bộ và chuyển bộ sang chế độ thi.
 */
@Component
public class PracticeOnlyRule {

    private final QuestionRepository questions;

    PracticeOnlyRule(QuestionRepository questions) {
        this.questions = questions;
    }

    /** Thêm hoặc đổi câu sang dạng chỉ dùng ở bộ luyện tập. */
    public void requireAllowed(QuestionBank bank, QuestionType type) {
        if (type.practiceOnly() && (bank.isPlacement() || QuestionBank.EXAM.equals(bank.getMode()))) {
            throw ApiException.validation("type", "Dạng «" + type.label() + "» chỉ dùng trong bộ luyện tập, không dùng trong bộ chế độ thi hay đề đầu vào");
        }
    }

    /** Chuyển bộ sang chế độ thi khi bộ đang có câu chỉ dùng ở bộ luyện tập. */
    public void requireModeAllowed(long bankId, String newMode) {
        if (!QuestionBank.EXAM.equals(newMode)) {
            return;
        }
        Arrays.stream(QuestionType.values()).filter(QuestionType::practiceOnly)
                .filter(t -> questions.countByBankIdAndType(bankId, t.name()) > 0)
                .findFirst()
                .ifPresent(t -> {
                    throw ApiException.validation("mode", "Bộ có câu «" + t.label() + "» nên không chuyển sang chế độ thi được");
                });
    }
}
