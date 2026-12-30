package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.placement.repository.PlacementStepRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Chuyển phần và chốt lượt. Người gọi đang giữ khóa dòng lượt. */
@Component
class PlacementProgress {

    private static final TypeReference<Map<String, SkillResult>> SKILLS = new TypeReference<>() {};

    private final PlacementStepRepository steps;
    private final PlacementManualGradeRepository grades;
    private final PlacementAttemptRepository attempts;
    private final PlacementScales scales;
    private final BankReader banks;
    private final ObjectMapper mapper;

    PlacementProgress(PlacementStepRepository steps, PlacementManualGradeRepository grades, PlacementAttemptRepository attempts,
                      PlacementScales scales, BankReader banks, ObjectMapper mapper) {
        this.steps = steps;
        this.grades = grades;
        this.attempts = attempts;
        this.scales = scales;
        this.banks = banks;
        this.mapper = mapper;
    }

    /** Theo thứ tự hiện tại (đã tính phần bị hoãn). */
    List<PlacementStep> steps(long attemptId) {
        var found = new ArrayList<>(steps.findByAttemptIdOrderByPositionAsc(attemptId));
        found.sort(Comparator.comparingInt(PlacementStep::getPosition));
        return found;
    }

    /** Điểm chấm tay đã chấm, theo kỹ năng. */
    Map<String, PlacementManualGrade> graded(long attemptId) {
        return grades.findByAttemptIdIn(List.of(attemptId)).stream().filter(PlacementManualGrade::graded)
                .collect(Collectors.toMap(PlacementManualGrade::getSkill, g -> g));
    }

    void ensureGrade(long attemptId, String skill) {
        if (grades.findByAttemptIdAndSkill(attemptId, skill).isEmpty()) {
            grades.saveAndFlush(new PlacementManualGrade(attemptId, skill));
        }
    }

    /**
     * Gọi sau mỗi lần đổi phần hoặc điểm: phần Nói vừa tới lượt thì ghi giờ và đưa vào hàng chấm; xong hết thì nộp lượt
     * và tính kết quả chung khi đủ điểm.
     */
    void advance(PlacementAttempt a, Instant now) {
        var all = steps(a.getId());
        var current = PlacementStage.current(all);
        if (current == null) {
            if (!a.submitted()) {
                a.complete(now);
            }
            total(a, all);
        } else if (PlacementParts.SPEAKING.equals(current.getSkill()) && current.getStartedAt() == null) {
            current.start(now);
            steps.save(current);
            ensureGrade(a.getId(), PlacementParts.SPEAKING);
            freeGrader(a.getId());
        }
        attempts.save(a);
    }

    /** Nói tới lượt lại sau khi hoãn: người giữ cũ chưa chấm thì nhả để ai đang trực cũng nhận được. */
    private void freeGrader(long attemptId) {
        grades.findByAttemptIdAndSkill(attemptId, PlacementParts.SPEAKING)
                .filter(g -> !g.graded() && g.getGraderId() != null).ifPresent(g -> {
                    g.release();
                    grades.save(g);
                });
    }

    private void total(PlacementAttempt a, List<PlacementStep> all) {
        var manual = graded(a.getId());
        // D-269: thiếu kỹ năng của đề thì không có band tổng
        if (a.isPartial() || PlacementStage.of(all, manual.keySet()) != PlacementStage.DONE) {
            a.overall(null, null);
            return;
        }
        var parts = new ArrayList<PlacementScale.Grade>();
        if (a.getSkillResults() != null) {
            mapper.convertValue(a.getSkillResults(), SKILLS).values()
                    .forEach(r -> parts.add(new PlacementScale.Grade(r.band(), r.level())));
        }
        all.stream().map(s -> manual.get(s.getSkill())).filter(g -> g != null)
                .forEach(g -> parts.add(new PlacementScale.Grade(g.getBand(), g.getLevel())));
        var kind = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId()).kind();
        var overall = scales.require(kind).overall(parts);
        a.overall(overall.band(), overall.level());
    }
}
