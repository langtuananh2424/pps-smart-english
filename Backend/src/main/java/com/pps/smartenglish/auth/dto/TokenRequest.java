package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TokenRequest(@NotBlank(message = "{token_required}")
        @Size(max = 200, message = "{invalid_token}") String token) {}
