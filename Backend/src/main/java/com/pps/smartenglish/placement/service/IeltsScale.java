package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.repository.PlacementBandRuleRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class IeltsScale implements PlacementScale {
    private final PlacementBandRuleRepository rules;
    private final CourseRecommender recommender;

    IeltsScale(PlacementBandRuleRepository rules, CourseRecommender recommender) {
        this.rules = rules;
        this.recommender = recommender;
    }

    @Override
    public String kind() {
        return QuestionBank.IELTS;
    }

    @Override
    public Outcome convert(long bankId, Map<String, BigDecimal> percents) {
        var bandRules = rules.findAllByOrderBySkillAscMinPercentAsc();
        Map<String, Grade> skills = new HashMap<>();
        percents.forEach((skill, percent) -> skills.put(skill, new Grade(Bands.bandFor(bandRules, skill, percent), null)));
        return new Outcome(skills, overall(skills.values()));
    }

    @Override
    public Grade overall(Collection<Grade> skills) {
        return new Grade(Bands.overall(skills.stream().map(Grade::band).filter(Objects::nonNull).toList()), null);
    }

    @Override
    public void requirePublishable(long bankId, Set<String> skills) {
        for (String skill : skills) {
            if (!rules.existsBySkill(skill)) {
                throw ApiException.invalid("bandRules", "placement_band_rules_missing", skill);
            }
        }
    }

    @Override
    public Map<Long, CourseRef> recommend(Collection<PlacementAttempt> attempts) {
        Map<Long, CourseRef> result = new HashMap<>();
        if (attempts.stream().noneMatch(a -> a.getOverallBand() != null)) {
            return result;
        }
        var ranged = recommender.ranged();
        for (PlacementAttempt a : attempts) {
            if (a.getOverallBand() != null) {
                CourseRecommender.recommend(ranged, a.getOverallBand()).ifPresent(course -> result.put(a.getId(), course));
            }
        }
        return result;
    }
}
