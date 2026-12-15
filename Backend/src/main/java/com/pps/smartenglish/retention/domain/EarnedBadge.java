package com.pps.smartenglish.retention.domain;

import java.time.Instant;

/** Một dòng user_badges: huy hiệu đã đạt; seenAt null khi học viên chưa xem hộp chúc mừng. */
public record EarnedBadge(String code, Instant earnedAt, Instant seenAt) {}
