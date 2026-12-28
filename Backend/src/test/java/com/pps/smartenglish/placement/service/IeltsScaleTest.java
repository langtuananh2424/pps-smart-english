package com.pps.smartenglish.placement.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.placement.domain.PlacementBandRule;
import com.pps.smartenglish.placement.domain.PlacementBankBandRule;
import com.pps.smartenglish.placement.repository.PlacementBandRuleRepository;
import com.pps.smartenglish.placement.repository.PlacementBankBandRuleRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-267: mỗi kỹ năng lấy đúng một nguồn, bảng riêng của đề hoặc bảng chung. */
class IeltsScaleTest {
    private final PlacementBandRuleRepository shared = mock(PlacementBandRuleRepository.class);
    private final PlacementBankBandRuleRepository own = mock(PlacementBankBandRuleRepository.class);
    private final IeltsScale scale = new IeltsScale(shared, own, mock(CourseRecommender.class));

    private void tables(List<PlacementBandRule> common, List<PlacementBankBandRule> bank) {
        when(shared.findAllByOrderBySkillAscMinPercentAsc()).thenReturn(common);
        when(own.findByBankIdOrderBySkillAscMinPercentAsc(1)).thenReturn(bank);
        for (var rule : common) {
            when(shared.existsBySkill(rule.getSkill())).thenReturn(true);
        }
    }

    private static PlacementBandRule common(String skill, int min, String band) {
        return new PlacementBandRule(skill, min, new BigDecimal(band));
    }

    private static PlacementBankBandRule bank(String skill, int min, String band) {
        return new PlacementBankBandRule(1, skill, min, new BigDecimal(band));
    }

    private String band(String skill, int percent) {
        return scale.convert(1, Map.of(skill, BigDecimal.valueOf(percent))).skills().get(skill).band().toPlainString();
    }

    @Test
    void eachSkillUsesExactlyOneTable() {
        tables(List.of(common("READING", 0, "3.0"), common("READING", 80, "8.0"), common("GRAMMAR", 0, "4.0")),
                List.of(bank("READING", 50, "6.0"), bank("LISTENING", 0, "5.0")));
        assertEquals("6.0", band("READING", 90)); // dòng 80% của bảng chung không được trộn vào
        assertEquals("0.0", band("READING", 40)); // dưới mốc thấp nhất của bảng riêng: không rơi về bảng chung
        assertEquals("4.0", band("GRAMMAR", 10));
        assertEquals("5.0", band("LISTENING", 10));
    }

    @Test
    void sharedOnlyWhenBankHasNoTable() {
        tables(List.of(common("READING", 0, "3.0"), common("READING", 80, "8.0")), List.of());
        assertEquals("8.0", band("READING", 90));
    }

    @Test
    void publishNeedsOwnOrSharedRuleForEverySkill() {
        tables(List.of(common("GRAMMAR", 0, "4.0")), List.of(bank("READING", 0, "3.0")));
        assertDoesNotThrow(() -> scale.requirePublishable(1, Set.of("READING", "GRAMMAR")));
        assertThrows(ApiException.class, () -> scale.requirePublishable(1, Set.of("LISTENING")));
    }
}
