package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record TokenRequest(@NotBlank(message = "{token_required}") String token) {}
