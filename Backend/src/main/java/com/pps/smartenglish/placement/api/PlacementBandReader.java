package com.pps.smartenglish.placement.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface PlacementBandReader {

    record PlacementBand(BigDecimal overall, Instant at) {}

    /** Band của lượt đầu vào nộp gần nhất; rỗng khi chưa nộp hoặc lượt đó chưa có band. */
    Optional<PlacementBand> latestBand(long userId);
}
