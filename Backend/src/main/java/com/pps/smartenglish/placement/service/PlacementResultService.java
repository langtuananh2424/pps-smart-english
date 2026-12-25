package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.dto.PlacementDtos.ManualSkill;
import com.pps.smartenglish.placement.dto.PlacementDtos.MyPlacement;
import com.pps.smartenglish.placement.dto.PlacementDtos.Recommendation;
import com.pps.smartenglish.placement.dto.PlacementDtos.Result;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final ObjectMapper mapper;

    PlacementResultService(PlacementAttemptRepository attempts, BankReader banks, CourseRecommender recommender, PlacementScales scales,
                           PlacementManualGradeRepository grades, ObjectMapper mapper) {
        this.grades = grades;
        this.attempts = attempts;
        this.banks = banks;
        this.recommender = recommender;
        this.scales = scales;
        this.mapper = mapper;
    }

    /** Lượt phải đã nộp. Khách không được gợi ý khóa (D-262). */
    Result of(PlacementAttempt a) {
        var bank = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId());
        var course = a.getUserId() == null ? null : scales.require(bank.kind()).recommend(List.of(a)).get(a.getId());
        return of(a, bank, course);
    }

    private Result of(PlacementAttempt a, PlacementBank bank, CourseRef course) {
        Map<String, SkillResult> skills = mapper.convertValue(a.getSkillResults(), SKILLS);
        var manual = manualSkills(a);
        var pending = pendingSkills(a.hasWriting(), a.hasSpeaking(), manual);
        if (a.getUserId() != null && !pending.isEmpty()) {
            // D-262: trong lúc chờ chấm, gợi ý theo band tạm của phần tự chấm
            var provisional = Bands.overall(skills.values().stream().map(SkillResult::band).filter(Objects::nonNull).toList());
            course = recommender.recommend(provisional).orElse(null);
        }
        return new Result(a.getId(), bank.id(), bank.title(), bank.kind(), a.getSubmittedAt(), skills, a.getOverallBand(),
                a.getOverallLevel(), course, pending, manual);
    }

    /** Điểm giáo viên đã chấm; rỗng với lượt không có phần Viết. */
    Map<String, ManualSkill> manualSkills(PlacementAttempt a) {
        return a.hasWriting() ? manualSkills(grades.findByAttemptIdIn(List.of(a.getId()))) : Map.of();
    }

    static Map<String, ManualSkill> manualSkills(List<PlacementManualGrade> rows) {
        return rows.stream().filter(g -> g.getBand() != null)
                .collect(Collectors.toMap(PlacementManualGrade::getSkill, g -> new ManualSkill(g.getBand(), g.getComment())));
    }

    static List<String> pendingSkills(boolean hasWriting, boolean hasSpeaking, Map<String, ManualSkill> manual) {
        return Stream.of(hasWriting ? PlacementParts.WRITING : null, hasSpeaking ? PlacementParts.SPEAKING : null)
                .filter(skill -> skill != null && !manual.containsKey(skill)).toList();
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
