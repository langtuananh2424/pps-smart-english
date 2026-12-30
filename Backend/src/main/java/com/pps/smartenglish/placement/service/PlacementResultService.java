package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.dto.PlacementDtos.ManualSkill;
import com.pps.smartenglish.placement.dto.PlacementDtos.MyPlacement;
import com.pps.smartenglish.placement.dto.PlacementDtos.Recommendation;
import com.pps.smartenglish.placement.dto.PlacementDtos.Result;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.placement.repository.PlacementStepRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-TEST-02: kết quả đã lưu và khóa gợi ý (FR-GOAL-03). Gợi ý tính lúc đọc để theo dải band hiện hành của khóa. */
@Service
public class PlacementResultService {

    private static final TypeReference<Map<String, SkillResult>> SKILLS = new TypeReference<>() {};

    private final PlacementAttemptRepository attempts;
    private final BankReader banks;
    private final CourseRecommender recommender;
    private final PlacementScales scales;
    private final PlacementManualGradeRepository grades;
    private final PlacementStepRepository steps;
    private final ObjectMapper mapper;

    PlacementResultService(PlacementAttemptRepository attempts, BankReader banks, CourseRecommender recommender, PlacementScales scales,
                           PlacementManualGradeRepository grades, PlacementStepRepository steps, ObjectMapper mapper) {
        this.grades = grades;
        this.steps = steps;
        this.attempts = attempts;
        this.banks = banks;
        this.recommender = recommender;
        this.scales = scales;
        this.mapper = mapper;
    }

    /** Lượt đã nộp, hoặc lượt theo từng phần đã xong ít nhất một phần (submittedAt còn trống). Khách không được gợi ý khóa. */
    Result of(PlacementAttempt a) {
        var bank = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId());
        var course = a.getUserId() == null ? null : scales.require(bank.kind()).recommend(List.of(a)).get(a.getId());
        return of(a, bank, course);
    }

    private Result of(PlacementAttempt a, PlacementBank bank, CourseRef course) {
        Map<String, SkillResult> skills = a.getSkillResults() == null ? Map.of() : mapper.convertValue(a.getSkillResults(), SKILLS);
        var manual = manualSkills(a);
        var pending = pendingSkills(a, manual);
        if (a.getUserId() != null && (a.isPartial() || !pending.isEmpty())) {
            // D-262: chờ chấm thì gợi ý tạm theo phần tự chấm; D-269: lượt partial tính cả điểm chấm tay
            var scale = scales.require(bank.kind());
            var grades = Stream.concat(
                    skills.values().stream().map(r -> new PlacementScale.Grade(r.band(), r.level())),
                    a.isPartial() ? manual.values().stream().map(m -> new PlacementScale.Grade(m.band(), m.level())) : Stream.empty())
                    .toList();
            // overall của danh sách rỗng là band 0.0: chưa có điểm nào thì không gợi ý
            course = grades.stream().allMatch(g -> g.band() == null && g.level() == null) ? null
                    : scale.recommend(scale.overall(grades)).orElse(null);
        }
        return new Result(a.getId(), bank.id(), bank.title(), bank.kind(), a.getSubmittedAt(), skills, a.getOverallBand(),
                a.getOverallLevel(), course, pending, manual, a.isPartial());
    }

    /** Điểm giáo viên đã chấm; rỗng với lượt một đồng hồ. */
    Map<String, ManualSkill> manualSkills(PlacementAttempt a) {
        return a.isStepped() ? grades.findByAttemptIdIn(List.of(a.getId())).stream().filter(PlacementManualGrade::graded)
                .collect(Collectors.toMap(PlacementManualGrade::getSkill,
                        g -> new ManualSkill(g.getBand(), g.getPercent(), g.getLevel(), g.getComment())))
                : Map.of();
    }

    /** Phần chấm tay của lượt còn thiếu điểm. */
    List<String> pendingSkills(PlacementAttempt a, Map<String, ManualSkill> manual) {
        if (!a.isStepped()) {
            return List.of();
        }
        var own = steps.findByAttemptIdOrderByPositionAsc(a.getId()).stream().map(PlacementStep::getSkill).toList();
        return Stream.of(PlacementParts.WRITING, PlacementParts.SPEAKING)
                .filter(skill -> own.contains(skill) && !manual.containsKey(skill)).toList();
    }

    @Transactional(readOnly = true)
    public MyPlacement mine(long userId) {
        var latest = attempts.findLatestSubmittedByBank(userId);
        if (latest.isEmpty()) {
            return new MyPlacement(null, List.of());
        }
        var byBank = banks.placementBanks(latest.stream().map(PlacementAttempt::getBankId).toList());
        var recommendations = new HashMap<Long, CourseRef>();
        latest.stream().collect(Collectors.groupingBy(a -> byBank.get(a.getBankId()).kind()))
                .forEach((kind, group) -> recommendations.putAll(scales.require(kind).recommend(group)));
        var results = latest.stream().map(a -> of(a, byBank.get(a.getBankId()), recommendations.get(a.getId()))).toList();
        return new MyPlacement(results.getFirst(), results);
    }

    @Transactional(readOnly = true)
    public Recommendation recommendation(long userId) {
        var a = latest(userId);
        if (a.isEmpty()) {
            return new Recommendation(null, "NO_PLACEMENT", null);
        }
        var band = a.get().getOverallBand();
        var course = recommender.recommend(band);
        return new Recommendation(course.orElse(null), course.isPresent() ? null : "NO_MATCHING_COURSE", band);
    }

    /** Lượt qua link mới nhất chưa xong, để học viên vào tiếp. */
    @Transactional(readOnly = true)
    public Long unfinishedLink(long userId) {
        return attempts.findUnfinishedLinkIds(userId, PageRequest.of(0, 1)).stream().findFirst().orElse(null);
    }

    private Optional<PlacementAttempt> latest(long userId) {
        return attempts.findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(userId);
    }
}
