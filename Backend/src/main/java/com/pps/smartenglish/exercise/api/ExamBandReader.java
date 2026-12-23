package com.pps.smartenglish.exercise.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

public interface ExamBandReader {

    /** Band tổng của lượt đã nộp gần nhất (D-63). */
    record Latest(BigDecimal overall, Instant at) {}

    Optional<Latest> latest(long userId);
}
