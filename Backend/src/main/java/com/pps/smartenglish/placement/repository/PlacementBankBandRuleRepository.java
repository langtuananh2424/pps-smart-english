package com.pps.smartenglish.placement.repository;

import com.pps.smartenglish.placement.domain.PlacementBankBandRule;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlacementBankBandRuleRepository extends JpaRepository<PlacementBankBandRule, Long> {
    List<PlacementBankBandRule> findByBankIdOrderBySkillAscMinPercentAsc(long bankId);

    List<PlacementBankBandRule> findByBankIdIn(Collection<Long> bankIds);
}
