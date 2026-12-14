package com.pps.smartenglish.auth.dto;

import java.time.Instant;

/** current: phiên của chính thiết bị đang gọi (nhận ra qua cookie refresh trên web). */
public record SessionResponse(Long id, String deviceLabel, Instant createdAt, Instant expiresAt, boolean current) {}
