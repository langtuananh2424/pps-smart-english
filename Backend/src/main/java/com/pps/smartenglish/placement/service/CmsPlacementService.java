package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.BankView;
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
public class CmsPlacementService {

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
        List<Question> qs = questions.findByBankIdOrderBySortOrderAscIdAsc(id).stream()
                .filter(q -> q.getArchivedAt() == null).toList();
        if (qs.isEmpty()) {
            throw ApiException.invalid("questions", "publish_questions_required");
        }
        // câu Viết do giáo viên chấm: không cần bảng band, nhưng đề phải còn phần tự chấm
        var autoSkills = qs.stream().map(Question::getSkill).filter(s -> !PlacementParts.manual(s))
                .collect(Collectors.toCollection(TreeSet::new));
        if (autoSkills.isEmpty()) {
            throw ApiException.invalid("questions", "placement_auto_question_required");
        }
        var skills = qs.stream().map(Question::getSkill).collect(Collectors.toSet());
        if (skills.contains(PlacementParts.SPEAKING) && !skills.contains(PlacementParts.WRITING)) {
            throw ApiException.invalid("questions", "placement_speaking_needs_writing"); // đề Nói chỉ mở sau khi nộp Viết
        }
        scales.require(bank.getPlacementKind()).requirePublishable(id, autoSkills);
        groups.requirePlayable(id, qs);
        return setStatus(bank, QuestionBank.PUBLISHED, "PUBLISH", qs.size());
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
        Set<String> seen = new HashSet<>();
        for (BandRuleInput r : input) {
            if (r.band().multiply(TWO).stripTrailingZeros().scale() > 0) {
                throw ApiException.invalid("band", "band_half_step");
            }
            if (!seen.add(r.skill() + ":" + r.minPercent())) {
                throw ApiException.invalid("rules", "placement_rule_duplicate", r.skill(), r.minPercent());
            }
        }
        var before = bandRules();
        rules.deleteAll(rules.findAll());
        rules.flush();
        rules.saveAll(input.stream().map(r -> new PlacementBandRule(r.skill(), r.minPercent(), r.band().setScale(1))).toList());
        rules.flush();
        var after = bandRules();
        audit.record("UPDATE", "PLACEMENT_BAND_RULES", PlacementConfig.ID, before, after);
        return after;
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
