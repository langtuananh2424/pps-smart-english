package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.api.PlacementBandReader;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class PlacementBandQueries implements PlacementBandReader {

    private final PlacementAttemptRepository placements;

    PlacementBandQueries(PlacementAttemptRepository placements) {
        this.placements = placements;
    }

    @Override
    public Optional<PlacementBand> latestBand(long userId) {
        return placements.findFirstByUserIdAndSubmittedAtIsNotNullAndOverallBandIsNotNullOrderBySubmittedAtDescIdDesc(userId)
                .map(a -> new PlacementBand(a.getOverallBand(), a.getSubmittedAt()));
    }
}
