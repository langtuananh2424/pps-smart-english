package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementLevelRule;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementLevelRuleRepository extends JpaRepository<PlacementLevelRule, Long> {
    List<PlacementLevelRule> findByBankIdOrderBySkillAscMinPercentAsc(long bankId);
}
