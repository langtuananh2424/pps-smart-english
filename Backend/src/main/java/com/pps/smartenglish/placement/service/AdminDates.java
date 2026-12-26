package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.time.Instant;

/** Chặn ngày gõ nhầm quá xa, gồm cả ngày PostgreSQL không lưu được. */
final class AdminDates {

    private static final Duration RANGE = Duration.ofDays(3650);

    private AdminDates() {}

    static void requireNear(String field, Instant value, Instant now) {
        if (value.isAfter(now.plus(RANGE)) || value.isBefore(now.minus(RANGE))) {
            throw ApiException.invalid(field, "placement_date_too_far");
        }
    }
}
