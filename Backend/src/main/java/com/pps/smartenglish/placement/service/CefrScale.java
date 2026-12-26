package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementLevelRule;
import com.pps.smartenglish.placement.domain.PlacementLevelCourse;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.repository.PlacementLevelRuleRepository;
import com.pps.smartenglish.placement.repository.PlacementLevelCourseRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class CefrScale implements PlacementScale {
    private final PlacementLevelRuleRepository rules;
    private final PlacementLevelCourseRepository levelCourses;
    private final CourseOutlineReader courses;

    CefrScale(PlacementLevelRuleRepository rules, PlacementLevelCourseRepository levelCourses, CourseOutlineReader courses) {
        this.rules = rules;
        this.levelCourses = levelCourses;
        this.courses = courses;
    }

    @Override
    public String kind() {
        return QuestionBank.CEFR;
    }

    @Override
    public Outcome convert(long bankId, Map<String, BigDecimal> percents) {
        var rows = rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        Map<String, Grade> skills = new HashMap<>();
        percents.forEach((skill, percent) -> skills.put(skill, new Grade(null, levelFor(rows, skill, percent))));
        return new Outcome(skills, overall(skills.values()));
    }

    @Override
    public Grade overall(Collection<Grade> skills) {
        CefrLevel overall = null;
        if (!skills.isEmpty() && skills.stream().allMatch(g -> g.level() != null)) {
            int sum = skills.stream().mapToInt(g -> g.level().ordinal()).sum();
            int index = BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(skills.size()), 0, RoundingMode.HALF_UP).intValueExact();
            overall = CefrLevel.values()[index];
        }
        return new Grade(null, overall);
    }

    private static CefrLevel levelFor(List<PlacementLevelRule> rows, String skill, BigDecimal percent) {
        var skillRows = rows.stream().filter(r -> r.getSkill().equals(skill)).toList();
        if (skillRows.isEmpty()) {
            return null;
        }
        return skillRows.stream().filter(r -> BigDecimal.valueOf(r.getMinPercent()).compareTo(percent) <= 0)
                .max(Comparator.comparingInt(PlacementLevelRule::getMinPercent)).map(PlacementLevelRule::getLevel)
                .orElse(CefrLevel.PRE_A1);
    }

    @Override
    public void requirePublishable(long bankId, Set<String> skills) {
        var rows = rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        if (!rows.isEmpty()) {
            var configured = rows.stream().map(PlacementLevelRule::getSkill).collect(Collectors.toSet());
            for (String skill : skills) {
                if (!configured.contains(skill)) {
                    throw ApiException.of(HttpStatus.BAD_REQUEST, "placement_level_rules_missing", skill)
                            .field("levelRules", "placement_level_rules_missing", skill);
                }
            }
        }
    }

    @Override
    public Map<Long, CourseRef> recommend(Collection<PlacementAttempt> attempts) {
        Map<Long, CourseRef> result = new HashMap<>();
        if (attempts.stream().noneMatch(a -> a.getOverallLevel() != null)) {
            return result;
        }
        var mappings = levelCourses.findAll();
        var summaries = courses.summaries(mappings.stream().map(PlacementLevelCourse::getCourseId).distinct().toList());
        Map<CefrLevel, CourseRef> published = new EnumMap<>(CefrLevel.class);
        for (var mapping : mappings) {
            var course = summaries.get(mapping.getCourseId());
            if (course != null && ContentStatus.PUBLISHED.equals(course.status())) {
                published.put(mapping.getLevel(), new CourseRef(course.id(), course.slug(), course.title()));
            }
        }
        for (var a : attempts) {
            var course = published.get(a.getOverallLevel());
            if (course != null) {
                result.put(a.getId(), course);
            }
        }
        return result;
    }
}
