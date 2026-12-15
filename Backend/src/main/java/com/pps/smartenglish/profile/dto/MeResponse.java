package com.pps.smartenglish.profile.dto;

import com.pps.smartenglish.profile.domain.SelfLevel;

/** email null khi tài khoản không có email (D-208). */
public record MeResponse(Long id, String username, String email, boolean emailVerified, String role, String displayName,
                         SelfLevel selfLevel, String timezone, boolean hasPassword) {}
