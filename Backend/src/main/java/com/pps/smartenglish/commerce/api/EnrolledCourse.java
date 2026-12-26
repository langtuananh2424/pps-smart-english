package com.pps.smartenglish.commerce.api;

import java.time.Instant;

public record EnrolledCourse(Long courseId, String slug, String title, String targetType, String status, Instant expiresAt,
                             boolean direct, Instant directExpiresAt) {

    /** Chỉ còn quyền mở kèm (FR-COM-08). */
    public boolean bonusOnly(Instant now) {
        return !direct || (directExpiresAt != null && !directExpiresAt.isAfter(now));
    }
}
