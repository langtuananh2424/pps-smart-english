package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "{token_required}") @Size(max = 200, message = "{invalid_token}") String token,
        @NotBlank(message = "{password_required}") @Size(min = 8, message = "{password_min}")
        @Size(max = 200, message = "{password_input_too_long}") String newPassword) {}
