package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "{token_required}") String token,
        @NotBlank(message = "{password_required}") @Size(min = 8, message = "{password_min}") String newPassword) {}
