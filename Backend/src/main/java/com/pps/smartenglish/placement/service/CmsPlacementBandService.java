package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.port.PublishedBankCheck;
import com.pps.smartenglish.placement.domain.PlacementBankBandRule;
import com.pps.smartenglish.placement.dto.PlacementDtos.BandRuleInput;
import com.pps.smartenglish.placement.dto.PlacementDtos.BandRuleView;
import com.pps.smartenglish.placement.repository.PlacementBankBandRuleRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Bảng quy đổi band riêng của đề đầu vào IELTS (FR-ADM-06, D-267). */
@Service
public class CmsPlacementBandService {
    private final BankReader banks;
    private final PlacementBankBandRuleRepository rules;
    private final PublishedBankCheck published;
    private final AuditRecorder audit;

    CmsPlacementBandService(BankReader banks, PlacementBankBandRuleRepository rules, PublishedBankCheck published, AuditRecorder audit) {
        this.banks = banks;
        this.rules = rules;
        this.published = published;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<BandRuleView> bankBandRules(long bankId) {
        requireIelts(banks.placementBanks(List.of(bankId)).get(bankId));
        return views(rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId));
    }

    /** Thay toàn bộ bảng riêng; danh sách rỗng = xóa, đề quay về bảng chung. */
    @Transactional
    public List<BandRuleView> replaceBankBandRules(long bankId, List<BandRuleInput> input) {
        requireIelts(banks.lockPlacementBank(bankId).orElse(null));
        CmsPlacementService.requireValidBandRules(input);
        var existing = rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        var before = views(existing);
        rules.deleteAll(existing);
        rules.flush();
        rules.saveAll(input.stream()
                .map(r -> new PlacementBankBandRule(bankId, r.skill(), r.minPercent(), r.band().setScale(1))).toList());
        rules.flush();
        published.requireStillPublishable(bankId);
        var after = views(rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId));
        audit.record("UPDATE", "PLACEMENT_BANK_BAND_RULES", bankId, before, after);
        return after;
    }

    private static void requireIelts(BankReader.PlacementBank bank) {
        if (bank == null || !QuestionBank.IELTS.equals(bank.kind())) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "bank_not_found").message("placement_bank_not_found");
        }
    }

    private static List<BandRuleView> views(List<PlacementBankBandRule> rows) {
        return rows.stream().map(r -> new BandRuleView(r.getSkill(), r.getMinPercent(), r.getBand())).toList();
    }
}
