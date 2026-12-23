package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.api.BankReader.PlacementBank;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.dto.PlacementDtos.MyPlacement;
import com.pps.smartenglish.placement.dto.PlacementDtos.Recommendation;
import com.pps.smartenglish.placement.dto.PlacementDtos.Result;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-TEST-02: kết quả đã lưu và khóa gợi ý (FR-GOAL-03). Gợi ý tính lúc đọc để theo dải band hiện hành của khóa. */
@Service
public class PlacementResultService {

    private static final TypeReference<Map<String, SkillResult>> SKILLS = new TypeReference<>() {};

    private final PlacementAttemptRepository attempts;
    private final BankReader banks;
    private final CourseRecommender recommender;
    private final ObjectMapper mapper;

    PlacementResultService(PlacementAttemptRepository attempts, BankReader banks, CourseRecommender recommender, ObjectMapper mapper) {
        this.attempts = attempts;
        this.banks = banks;
        this.recommender = recommender;
        this.mapper = mapper;
    }

    /** Lượt phải đã nộp. */
    Result of(PlacementAttempt a) {
        var bank = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId());
        var band = a.getOverallBand();
        return of(a, bank, band == null ? null : recommender.recommend(band).orElse(null));
    }

    private Result of(PlacementAttempt a, PlacementBank bank, CourseRef course) {
        return new Result(a.getId(), bank.id(), bank.title(), bank.kind(), a.getSubmittedAt(), mapper.convertValue(a.getSkillResults(), SKILLS),
                a.getOverallBand(), course);
    }

    @Transactional(readOnly = true)
    public MyPlacement mine(long userId) {
        var latest = attempts.findLatestSubmittedByBank(userId);
        if (latest.isEmpty()) {
            return new MyPlacement(null, List.of());
        }
        var byBank = banks.placementBanks(latest.stream().map(PlacementAttempt::getBankId).toList());
        var ranged = latest.stream().anyMatch(a -> a.getOverallBand() != null) ? recommender.ranged() : List.<Course>of();
        var results = latest.stream().map(a -> of(a, byBank.get(a.getBankId()),
                a.getOverallBand() == null ? null : CourseRecommender.recommend(ranged, a.getOverallBand()).orElse(null))).toList();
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

    private Optional<PlacementAttempt> latest(long userId) {
        return attempts.findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(userId);
    }
}
