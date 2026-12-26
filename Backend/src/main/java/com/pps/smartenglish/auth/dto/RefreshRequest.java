package com.pps.smartenglish.auth.dto;

/** Body tùy chọn của refresh/logout cho mobile (không có cookie). */
public record RefreshRequest(@jakarta.validation.constraints.Size(max = 200, message = "{invalid_token}") String refreshToken) {}
