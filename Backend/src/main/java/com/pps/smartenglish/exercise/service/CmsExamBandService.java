package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.ExamBandRule;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.dto.ExamBandDtos.RuleInput;
import com.pps.smartenglish.exercise.dto.ExamBandDtos.RuleView;
import com.pps.smartenglish.exercise.repository.ExamBandRuleRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-ADM-06, FR-EXAM-03, D-12: bảng quy đổi % điểm kỹ năng -> band (D-167) của một đề thi khóa. Chạy cho quyền cms.content.
 * Đề đầu vào có bảng riêng (CmsPlacementService), nên chỉ nhận bộ EXAM không phải đầu vào.
 */
@Service
public class CmsExamBandService {

    private static final BigDecimal WRITING_BAND_MAX = BigDecimal.valueOf(9);

    private final QuestionBankRepository banks;
    private final ExamBandRuleRepository rules;
    private final AuditRecorder audit;
    private final QuestionRepository questions;
    private final GraderRegistry graders;

    CmsExamBandService(QuestionBankRepository banks, ExamBandRuleRepository rules, AuditRecorder audit,
                       QuestionRepository questions, GraderRegistry graders) {
        this.questions = questions;
        this.graders = graders;
        this.banks = banks;
        this.rules = rules;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<RuleView> rules(long bankId) {
        requireExamBank(bankId);
        return views(bankId);
    }

    /** Thay toàn bộ bảng của đề; mỗi (kỹ năng, minPercent) một dòng. */
    @Transactional
    public List<RuleView> replace(long bankId, List<RuleInput> input) {
        requireExamBank(bankId);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < input.size(); i++) {
            RuleInput r = input.get(i);
            if (r.minPercent().stripTrailingZeros().scale() > 0) {
                throw ApiException.invalid("rules[" + i + "].minPercent", "exam_percent_range");
            }
            if (QuestionType.WRITING.name().equals(r.skill()) && (r.band().compareTo(WRITING_BAND_MAX) > 0
                    || r.band().multiply(BigDecimal.TWO).stripTrailingZeros().scale() > 0)) {
                throw ApiException.invalid("rules[" + i + "].band", "exam_writing_band_range");
            }
            int minPercent = r.minPercent().intValueExact();
            if (!seen.add(r.skill() + ":" + minPercent)) {
                throw ApiException.invalid("rules", "exam_rule_duplicate", r.skill(), minPercent);
            }
        }
        if (!input.isEmpty()) {
            requireSkills(bankId);
        }
        var before = views(bankId);
        rules.deleteByBank(bankId);
        rules.saveAll(input.stream().map(r -> new ExamBandRule(bankId, r.skill(), r.minPercent().intValueExact(), r.band().setScale(1, java.math.RoundingMode.HALF_UP))).toList());
        rules.flush();
        var after = views(bankId);
        audit.record("UPDATE", "EXAM_BAND_RULES", bankId, before, after);
        return after;
    }

    /** D-164: bộ thi khóa có bảng band thì mọi câu tự chấm còn hiệu lực phải có skill, nếu không xuất bản bị từ chối. */
    public void requireSkillsIfBanded(QuestionBank bank) {
        if (QuestionBank.EXAM.equals(bank.getMode()) && !bank.isPlacement() && !rules.findByBankIdOrderBySkillAscMinPercentAsc(bank.getId()).isEmpty()) {
            requireSkills(bank.getId());
        }
    }

    private void requireSkills(long bankId) {
        List<Long> missing = questions.findActiveByBankId(bankId).stream()
                .filter(q -> q.getSkill() == null && graders.isAutoGraded(q.getType())).map(Question::getId).toList();
        if (!missing.isEmpty()) {
            throw ApiException.invalid("skill", "exam_band_skill_missing").details(Map.of("questionIds", missing));
        }
    }

    private List<RuleView> views(long bankId) {
        return rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId).stream()
                .map(r -> new RuleView(r.getSkill(), r.getMinPercent(), r.getBand())).toList();
    }

    private void requireExamBank(long bankId) {
        banks.findById(bankId).filter(b -> QuestionBank.EXAM.equals(b.getMode()) && !b.isPlacement())
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "bank_not_found")
                    .message("exam_bank_not_found"));
    }
}
