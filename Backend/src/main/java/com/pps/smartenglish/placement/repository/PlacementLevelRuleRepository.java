package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementLevelRule;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementLevelRuleRepository extends JpaRepository<PlacementLevelRule, Long> {
    List<PlacementLevelRule> findByBankIdOrderBySkillAscMinPercentAsc(long bankId);
    List<PlacementLevelRule> findByBankIdIsNullOrderBySkillAscMinPercentAsc();
    List<PlacementLevelRule> findByBankIdIn(Collection<Long> bankIds);
    boolean existsByBankIdIsNullAndSkill(String skill);
}
