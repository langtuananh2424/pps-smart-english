package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.listening.ForcedResultService;
import com.pps.smartenglish.exercise.listening.ForcedRules;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedPartsView;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-224: trạng thái nộp theo part của học viên trước khi bắt đầu lượt Luyện ép, để web biết part kế tiếp và đã đủ bài chưa. */
@Service
public class ForcedPartsService {

    private static final ForcedPartsView NONE = new ForcedPartsView(false, false, null, null, null, null, List.of());

    private final BankGate gate;
    private final ExamService exam;
    private final QuestionBankRepository banks;
    private final AttemptModes modes;
    private final ForcedRules rules;
    private final ForcedResultService results;

    ForcedPartsService(BankGate gate, ExamService exam, QuestionBankRepository banks, AttemptModes modes, ForcedRules rules,
                       ForcedResultService results) {
        this.gate = gate;
        this.exam = exam;
        this.banks = banks;
        this.modes = modes;
        this.rules = rules;
        this.results = results;
    }

    /** Tự học: quyền như xem bộ (khóa học, gate). */
    @Transactional(readOnly = true)
    public ForcedPartsView forBank(long userId, long bankId) {
        exam.guardView(userId, bankId);
        gate.requireReadable(bankId, userId);
        var bank = banks.findById(bankId).orElseThrow();
        if (!QuestionBank.LOCKED.equals(bank.getPlaybackMode())) {
            return NONE;
        }
        return results.partsOf(userId, bankId, null, rules.forBank(bankId), QuestionBank.EXAM.equals(modes.resolve(bank, null)));
    }

    /** Bài giao: người gọi đã kiểm họ là người nhận. forced = bài giao đã chốt Luyện ép, assignmentMode = chế độ của bài giao (có thể null). */
    @Transactional(readOnly = true)
    public ForcedPartsView forAssignment(long userId, long bankId, long assignmentId, boolean forced, String assignmentMode) {
        if (!forced) {
            return NONE;
        }
        var bank = banks.findById(bankId).orElseThrow();
        return results.partsOf(userId, bankId, assignmentId, rules.forAssignment(bankId, assignmentId),
                QuestionBank.EXAM.equals(modes.resolve(bank, assignmentMode)));
    }
}
