package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class PlacementScorer {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    record Scored(Map<String, SkillResult> skills, BigDecimal overallBand, CefrLevel overallLevel) {}

    private final GraderRegistry graders;
    private final PlacementScales scales;

    PlacementScorer(GraderRegistry graders, PlacementScales scales) {
        this.graders = graders;
        this.scales = scales;
    }

    Scored score(QuestionSet set, Map<Long, JsonNode> given, long bankId, String kind) {
        Map<String, BigDecimal> earned = new LinkedHashMap<>();
        Map<String, Integer> total = new LinkedHashMap<>();
        for (Question q : set.questions()) {
            if (q.getSkill() == null) {
                continue;
            }
            BigDecimal credit = graders.credit(q.getType(), set.inputOf(q), given.get(q.getId()));
            earned.merge(q.getSkill(), credit == null ? BigDecimal.ZERO : credit, BigDecimal::add);
            total.merge(q.getSkill(), 1, Integer::sum);
        }
        earned.replaceAll((skill, credit) -> credit.setScale(2, RoundingMode.HALF_UP));
        Map<String, BigDecimal> percents = new LinkedHashMap<>();
        total.forEach((skill, n) -> percents.put(skill, earned.get(skill).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP)));
        var outcome = scales.require(kind).convert(bankId, percents);
        Map<String, SkillResult> out = new LinkedHashMap<>();
        total.forEach((skill, n) -> {
            var grade = outcome.skills().get(skill);
            out.put(skill, new SkillResult(earned.get(skill), n, percents.get(skill), grade.band(), grade.level()));
        });
        return new Scored(out, outcome.overall().band(), outcome.overall().level());
    }
}
