package com.pps.smartenglish.commerce.api;

import java.time.Instant;

public record EnrolledCourse(Long courseId, String slug, String title, String targetType, String status, Instant expiresAt) {}
