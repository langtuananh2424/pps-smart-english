package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.placement.domain.BandThreshold;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import com.pps.smartenglish.placement.repository.PlacementBankBandRuleRepository;
import com.pps.smartenglish.placement.repository.PlacementBandRuleRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradeInput;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class IeltsScale implements PlacementScale {
    private static final BigDecimal MAX_BAND = BigDecimal.valueOf(9);

    private final PlacementBandRuleRepository rules;
    private final PlacementBankBandRuleRepository bankRules;
    private final CourseRecommender recommender;

    IeltsScale(PlacementBandRuleRepository rules, PlacementBankBandRuleRepository bankRules, CourseRecommender recommender) {
        this.rules = rules;
        this.bankRules = bankRules;
        this.recommender = recommender;
    }

    @Override
    public String kind() {
        return QuestionBank.IELTS;
    }

    @Override
    public Outcome convert(long bankId, Map<String, BigDecimal> percents) {
        var shared = rules.findAllByOrderBySkillAscMinPercentAsc();
        var own = bankRules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        Map<String, Grade> skills = new HashMap<>();
        // D-267: kỹ năng có bảng riêng thì chỉ dùng bảng riêng, không trộn dòng với bảng chung
        percents.forEach((skill, percent) -> skills.put(skill,
                new Grade(Bands.bandFor(hasSkill(own, skill) ? own : shared, skill, percent), null)));
        return new Outcome(skills, overall(skills.values()));
    }

    @Override
    public Grade overall(Collection<Grade> skills) {
        return new Grade(Bands.overall(skills.stream().map(Grade::band).filter(Objects::nonNull).toList()), null);
    }

    @Override
    public void requirePublishable(long bankId, Set<String> skills) {
        var own = bankRules.findByBankIdOrderBySkillAscMinPercentAsc(bankId);
        for (String skill : skills) {
            // câu giáo viên chấm không cần bảng band
            if (!PlacementParts.manual(skill) && !hasSkill(own, skill) && !rules.existsBySkill(skill)) {
                throw ApiException.invalid("bandRules", "placement_band_rules_missing", skill);
            }
        }
    }

    @Override
    public ManualScore manual(long bankId, String skill, GradeInput input) {
        BigDecimal band = input.band();
        if (band == null) {
            throw ApiException.invalid("band", "required");
        }
        if (band.signum() < 0 || band.compareTo(MAX_BAND) > 0) {
            throw ApiException.invalid("band", "placement_band_range");
        }
        if (band.multiply(BigDecimal.valueOf(2)).stripTrailingZeros().scale() > 0) {
            throw ApiException.invalid("band", "band_half_step");
        }
        return new ManualScore(band.setScale(1, RoundingMode.UNNECESSARY), null, null);
    }

    @Override
    public Optional<CourseRef> recommend(Grade overall) {
        return recommender.recommend(overall.band());
    }

    private static boolean hasSkill(List<? extends BandThreshold> table, String skill) {
        return table.stream().anyMatch(r -> r.getSkill().equals(skill));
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
