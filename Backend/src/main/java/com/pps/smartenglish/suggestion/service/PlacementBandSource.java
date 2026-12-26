package com.pps.smartenglish.suggestion.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.suggestion.dto.SuggestionDtos.Basis;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** D-254: lượt CEFR chưa có band nên không che kết quả IELTS. */
@Component
@Order(1)
class PlacementBandSource implements BandSource {

    private final PlacementAttemptRepository attempts;

    PlacementBandSource(PlacementAttemptRepository attempts) {
        this.attempts = attempts;
    }

    @Override
    public Optional<Reading> read(long userId) {
        return attempts.findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(userId)
                .map(a -> new Reading(Basis.PLACEMENT, a.getOverallBand(), skillBands(a.getSkillResults())));
    }

    /** skill_results: {SKILL: {band, ...}}; kỹ năng chưa có band (chưa chấm xong) bị bỏ qua. */
    static Map<String, BigDecimal> skillBands(JsonNode results) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        if (results == null || !results.isObject()) {
            return out;
        }
        results.fields().forEachRemaining(e -> {
            JsonNode band = e.getValue().get("band");
            if (band != null && band.isNumber()) {
                out.put(e.getKey(), band.decimalValue());
            }
        });
        return out;
    }
}
