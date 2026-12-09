package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.ai.domain.AiTask;
import com.pps.smartenglish.ai.service.AiQuotaService;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import org.springframework.stereotype.Component;

/** D-183, D-197, D-198: luật của bộ phản xạ nói (mọi câu là SPEAKING_REFLEX, đủ số câu) và cổng lượt lúc bắt đầu làm bộ. */
@Component
class ReflexSetRules {

    private final QuestionRepository questions;
    private final AiQuotaService quota;
    private final SpeakingReflexProperties props;

    ReflexSetRules(QuestionRepository questions, AiQuotaService quota, SpeakingReflexProperties props) {
        this.questions = questions;
        this.quota = quota;
        this.props = props;
    }

    /** Bộ có câu phản xạ nói thì: không trộn kiểu khác, số câu trong [minQuestions, maxQuestions]. Bộ khác bỏ qua. */
    void requirePublishable(long bankId) {
        long reflex = questions.countByBankIdAndType(bankId, QuestionType.SPEAKING_REFLEX.name());
        if (reflex == 0) {
            return;
        }
        if (reflex != questions.countByBankId(bankId)) {
            throw ApiException.validation("questions", "Bộ phản xạ nói chỉ gồm câu phản xạ nói, không trộn dạng khác");
        }
        if (reflex < props.minQuestions() || reflex > props.maxQuestions()) {
            throw ApiException.validation("questions", "Bộ phản xạ nói cần từ " + props.minQuestions() + " đến " + props.maxQuestions() + " câu");
        }
    }

    /** Bộ đã xuất bản không được lách luật sau khi xuất bản (thêm, đổi dạng, xóa câu): gọi sau mỗi thao tác ghi câu hỏi. */
    void requireStillValid(long bankId, String bankStatus) {
        if (QuestionBank.PUBLISHED.equals(bankStatus)) {
            requirePublishable(bankId);
        }
    }

    /** Hết lượt lúc vào bộ thì 402 (lỗi hết lượt như hiện có) và không mở lượt mới; bộ khác bỏ qua. */
    void requireQuotaToStart(long userId, long bankId, Long courseId) {
        if (questions.countByBankIdAndType(bankId, QuestionType.SPEAKING_REFLEX.name()) > 0) {
            quota.requireAvailable(userId, courseId, AiTask.REFLEX_SET);
        }
    }
}
