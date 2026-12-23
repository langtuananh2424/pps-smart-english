package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.placement.domain.CefrLevel;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.dto.PlacementDtos.CourseRef;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

interface PlacementScale {
    record Grade(BigDecimal band, CefrLevel level) {}
    record Outcome(Map<String, Grade> skills, Grade overall) {}

    String kind();
    Outcome convert(long bankId, Map<String, BigDecimal> percents);
    void requirePublishable(long bankId, Set<String> skills);
    Map<Long, CourseRef> recommend(Collection<PlacementAttempt> attempts);
}
