package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.catalog.api.CourseOutlineReader;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementConfig;
import com.pps.smartenglish.placement.domain.PlacementLevelCourse;
import com.pps.smartenglish.placement.domain.PlacementLevelRule;
import com.pps.smartenglish.placement.dto.PlacementDtos.LevelCourseInput;
import com.pps.smartenglish.placement.dto.PlacementDtos.LevelCourseView;
import com.pps.smartenglish.placement.dto.PlacementDtos.LevelRuleInput;
import com.pps.smartenglish.placement.dto.PlacementDtos.LevelRuleView;
import com.pps.smartenglish.placement.repository.PlacementConfigRepository;
import com.pps.smartenglish.placement.repository.PlacementLevelCourseRepository;
import com.pps.smartenglish.placement.repository.PlacementLevelRuleRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CmsPlacementLevelService {
    private final BankReader banks;
    private final PlacementLevelRuleRepository rules;
    private final PlacementLevelCourseRepository levelCourses;
    private final PlacementConfigRepository config;
    private final CourseOutlineReader courses;
    private final AuditRecorder audit;
    private final CmsPlacementService placement;

    CmsPlacementLevelService(BankReader banks, PlacementLevelRuleRepository rules, PlacementLevelCourseRepository levelCourses,
                             PlacementConfigRepository config, CourseOutlineReader courses, AuditRecorder audit,
                             CmsPlacementService placement) {
        this.banks = banks;
        this.rules = rules;
        this.levelCourses = levelCourses;
        this.config = config;
        this.courses = courses;
        this.audit = audit;
        this.placement = placement;
    }

    @Transactional(readOnly = true)
    public List<LevelRuleView> levelRules(long bankId) {
        requireCefr(banks.placementBanks(List.of(bankId)).get(bankId));
        return ruleViews(rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId));
    }

    @Transactional
    public List<LevelRuleView> replaceLevelRules(long bankId, List<LevelRuleInput> input) {
        requireCefr(banks.lockPlacementBank(bankId).orElse(null));
        var replacement = parse(bankId, input);
        var existing = rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        var after = save(existing, replacement, "PLACEMENT_LEVEL_RULES", bankId);
        placement.requireStillPublishable(bankId); // lỗi thì cả giao dịch hoàn lại
        return after;
    }

    @Transactional(readOnly = true)
    public List<LevelRuleView> sharedLevelRules() {
        return ruleViews(rules.findByBankIdIsNullOrderBySkillAscMinPercentAsc());
    }

    /** Thay toàn bộ bảng CEFR chung (D-268). */
    @Transactional
    public List<LevelRuleView> replaceSharedLevelRules(List<LevelRuleInput> input) {
        config.lockCurrent().orElseThrow(); // tuần tự với xuất bản đề
        var replacement = parse(null, input);
        var existing = rules.findByBankIdIsNullOrderBySkillAscMinPercentAsc();
        var removed = existing.stream().map(PlacementLevelRule::getSkill).collect(Collectors.toSet());
        replacement.forEach(r -> removed.remove(r.getSkill()));
        placement.requireRemovedSkillsUnused(QuestionBank.CEFR, removed,
                ids -> rules.findByBankIdIn(ids).stream().map(r -> r.getBankId() + ":" + r.getSkill()),
                "placement_level_rules_in_use");
        return save(existing, replacement, "PLACEMENT_SHARED_LEVEL_RULES", PlacementConfig.ID);
    }

    private List<LevelRuleView> save(List<PlacementLevelRule> existing, List<PlacementLevelRule> replacement, String target,
                                     Object targetId) {
        var before = ruleViews(existing);
        rules.deleteAll(existing);
        rules.flush();
        rules.saveAll(replacement);
        rules.flush();
        var after = ruleViews(replacement);
        audit.record("UPDATE", target, targetId, before, after);
        return after;
    }

    private static List<PlacementLevelRule> parse(Long bankId, List<LevelRuleInput> input) {
        List<PlacementLevelRule> replacement = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (var rule : input) {
            if (rule.minPercent().stripTrailingZeros().scale() > 0) {
                throw ApiException.invalid("minPercent", "placement_percent_range");
            }
            int percent = rule.minPercent().intValueExact();
            if (!seen.add(rule.skill() + ":" + percent)) {
                throw ApiException.invalid("rules", "placement_rule_duplicate", rule.skill(), percent);
            }
            replacement.add(new PlacementLevelRule(bankId, rule.skill(), percent, CefrLevel.valueOf(rule.level())));
        }
        replacement.sort(Comparator.comparing(PlacementLevelRule::getSkill).thenComparingInt(PlacementLevelRule::getMinPercent));
        for (int i = 1; i < replacement.size(); i++) {
            var previous = replacement.get(i - 1);
            var next = replacement.get(i);
            if (previous.getSkill().equals(next.getSkill()) && previous.getLevel().compareTo(next.getLevel()) > 0) {
                throw ApiException.invalid("rules", "placement_level_decreasing", next.getSkill(), next.getMinPercent());
            }
        }
        return replacement;
    }

    @Transactional(readOnly = true)
    public List<LevelCourseView> levelCourses() {
        return courseViews(levelCourses.findAll());
    }

    @Transactional
    public List<LevelCourseView> replaceLevelCourses(List<LevelCourseInput> input) {
        // Khóa dòng cấu hình để tuần tự hóa PUT kể cả khi bảng ánh xạ đang rỗng.
        config.lockCurrent().orElseThrow();
        Map<CefrLevel, Long> replacement = new EnumMap<>(CefrLevel.class);
        for (var item : input) {
            var level = CefrLevel.valueOf(item.level());
            if (replacement.containsKey(level)) {
                throw ApiException.invalid("courses", "placement_level_duplicate", level);
            }
            replacement.put(level, item.courseId());
        }
        for (Long courseId : replacement.values().stream().filter(java.util.Objects::nonNull).distinct().sorted().toList()) {
            if (!courses.lockPublished(courseId)) {
                throw ApiException.invalid("courseId", "placement_level_course_invalid");
            }
        }
        var existing = levelCourses.findAll();
        var before = courseViews(existing);
        levelCourses.deleteAll(existing.stream().filter(row -> replacement.get(row.getLevel()) == null).toList());
        var rows = replacement.entrySet().stream().filter(e -> e.getValue() != null)
                .map(e -> new PlacementLevelCourse(e.getKey(), e.getValue())).toList();
        levelCourses.saveAll(rows);
        levelCourses.flush();
        var after = courseViews(rows);
        audit.record("UPDATE", "PLACEMENT_LEVEL_COURSES", PlacementConfig.ID, before, after);
        return after;
    }

    private static void requireCefr(BankReader.PlacementBank bank) {
        if (bank == null || !QuestionBank.CEFR.equals(bank.kind())) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "bank_not_found").message("placement_bank_not_found");
        }
    }

    private static List<LevelRuleView> ruleViews(List<PlacementLevelRule> rows) {
        return rows.stream().map(r -> new LevelRuleView(r.getSkill(), r.getMinPercent(), r.getLevel())).toList();
    }

    private List<LevelCourseView> courseViews(List<PlacementLevelCourse> rows) {
        var ids = rows.stream().collect(Collectors.toMap(PlacementLevelCourse::getLevel, PlacementLevelCourse::getCourseId));
        var summaries = courses.summaries(ids.values());
        return Arrays.stream(CefrLevel.values()).map(level -> {
            Long id = ids.get(level);
            var course = id == null ? null : summaries.get(id);
            return new LevelCourseView(level, id, course == null ? null : course.title());
        }).toList();
    }
}
