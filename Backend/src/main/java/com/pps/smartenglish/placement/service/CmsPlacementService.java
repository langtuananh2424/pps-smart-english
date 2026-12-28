package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.BankView;
import com.pps.smartenglish.exercise.port.PublishedBankCheck;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.CmsBankService;
import com.pps.smartenglish.placement.domain.PlacementBandRule;
import com.pps.smartenglish.placement.domain.PlacementConfig;
import com.pps.smartenglish.placement.dto.PlacementDtos.BandRuleInput;
import com.pps.smartenglish.placement.dto.PlacementDtos.BandRuleView;
import com.pps.smartenglish.placement.dto.PlacementDtos.ConfigView;
import com.pps.smartenglish.placement.repository.PlacementBandRuleRepository;
import com.pps.smartenglish.placement.repository.PlacementConfigRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CMS cho kiểm tra đầu vào (FR-ADM-06): xuất bản đề, số lần làm lại, bảng quy đổi band. Soạn câu hỏi dùng
 * chung CmsQuestionService. Chạy cho quyền cms.content.
 */
@Service
public class CmsPlacementService implements PublishedBankCheck {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final PlacementConfigRepository config;
    private final PlacementBandRuleRepository rules;
    private final PlacementGroups groups;
    private final PlacementScales scales;
    private final CmsWrites writes;
    private final AuditRecorder audit;

    CmsPlacementService(QuestionBankRepository banks, QuestionRepository questions, PlacementConfigRepository config,
                        PlacementBandRuleRepository rules, PlacementGroups groups, PlacementScales scales, CmsWrites writes, AuditRecorder audit) {
        this.banks = banks;
        this.questions = questions;
        this.config = config;
        this.rules = rules;
        this.groups = groups;
        this.scales = scales;
        this.writes = writes;
        this.audit = audit;
    }

    @Transactional
    public BankView publish(long id) {
        banks.lockById(id);
        QuestionBank bank = placementBank(id);
        return setStatus(bank, QuestionBank.PUBLISHED, "PUBLISH", requirePublishable(bank));
    }

    /** @return số câu của đề. */
    private int requirePublishable(QuestionBank bank) {
        List<Question> qs = questions.findActiveByBankId(bank.getId());
        if (qs.isEmpty()) {
            throw ApiException.invalid("questions", "publish_questions_required");
        }
        if (qs.stream().anyMatch(q -> q.getSkill() == null)) { // dữ liệu cũ: nhập lại câu Viết từng làm mất kỹ năng
            throw ApiException.invalid("skill", "placement_skill_missing");
        }
        // câu Viết do giáo viên chấm: không cần bảng band, nhưng đề phải còn phần tự chấm
        var autoSkills = qs.stream().map(Question::getSkill).filter(s -> !PlacementParts.manual(s))
                .collect(Collectors.toCollection(TreeSet::new));
        if (autoSkills.isEmpty()) {
            throw ApiException.invalid("questions", "placement_auto_question_required");
        }
        scales.require(bank.getPlacementKind()).requirePublishable(bank.getId(), autoSkills);
        groups.requirePlayable(bank.getId(), qs);
        return qs.size();
    }

    @Override
    public void requireStillPublishable(long bankId) {
        var bank = banks.findById(bankId).filter(b -> b.isPlacement() && QuestionBank.PUBLISHED.equals(b.getStatus())).orElse(null);
        if (bank == null) {
            return;
        }
        try {
            requirePublishable(bank);
        } catch (ApiException e) {
            // form soạn câu chỉ hiện error.message nên lý do phải nằm trong đó
            var reason = e.getFields().isEmpty() ? e.getMsg() : e.getFields().values().iterator().next();
            throw ApiException.of(HttpStatus.CONFLICT, "placement_published_invalid", reason);
        }
    }

    @Transactional
    public BankView unpublish(long id) {
        QuestionBank bank = placementBank(id);
        return setStatus(bank, QuestionBank.DRAFT, "UNPUBLISH", questions.countByBankId(id));
    }

    @Transactional(readOnly = true)
    public ConfigView config() {
        return new ConfigView(current().getMaxRetakes());
    }

    @Transactional
    public ConfigView updateConfig(Integer maxRetakes) {
        PlacementConfig row = current();
        var before = new ConfigView(row.getMaxRetakes());
        row.setMaxRetakes(maxRetakes);
        var after = new ConfigView(config.save(row).getMaxRetakes());
        audit.record("UPDATE", "PLACEMENT_CONFIG", PlacementConfig.ID, before, after);
        return after;
    }

    @Transactional(readOnly = true)
    public List<BandRuleView> bandRules() {
        return views(rules.findAllByOrderBySkillAscMinPercentAsc());
    }

    /** Thay toàn bộ bảng: band bước 0.5, mỗi (kỹ năng, minPercent) một dòng. */
    @Transactional
    public List<BandRuleView> replaceBandRules(List<BandRuleInput> input) {
        requireValidBandRules(input);
        var before = bandRules();
        rules.deleteAll(rules.findAll());
        rules.flush();
        rules.saveAll(input.stream().map(r -> new PlacementBandRule(r.skill(), r.minPercent(), r.band().setScale(1))).toList());
        rules.flush();
        var after = bandRules();
        audit.record("UPDATE", "PLACEMENT_BAND_RULES", PlacementConfig.ID, before, after);
        return after;
    }

    /** Band bước 0.5, mỗi (kỹ năng, minPercent) một dòng; dùng cho cả bảng chung và bảng riêng của đề. */
    static void requireValidBandRules(List<BandRuleInput> input) {
        Set<String> seen = new HashSet<>();
        for (BandRuleInput r : input) {
            if (r.band().multiply(TWO).stripTrailingZeros().scale() > 0) {
                throw ApiException.invalid("band", "band_half_step");
            }
            if (!seen.add(r.skill() + ":" + r.minPercent())) {
                throw ApiException.invalid("rules", "placement_rule_duplicate", r.skill(), r.minPercent());
            }
        }
    }

    private BankView setStatus(QuestionBank bank, String status, String action, long count) {
        var before = CmsBankService.view(bank, count);
        bank.setStatus(status);
        var after = CmsBankService.view(writes.save(banks, bank, "bank_save_conflict"), count);
        audit.record(action, "BANK", bank.getId(), before, after);
        return after;
    }

    /** Bộ không phải đề đầu vào coi như không tồn tại ở đường này. */
    private QuestionBank placementBank(long id) {
        return banks.findById(id).filter(QuestionBank::isPlacement)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "bank_not_found")
                    .message("placement_bank_not_found"));
    }

    private PlacementConfig current() {
        return config.findById(PlacementConfig.ID).orElseThrow();
    }

    private static List<BandRuleView> views(List<PlacementBandRule> rows) {
        return rows.stream().map(r -> new BandRuleView(r.getSkill(), r.getMinPercent(), r.getBand())).toList();
    }
}
