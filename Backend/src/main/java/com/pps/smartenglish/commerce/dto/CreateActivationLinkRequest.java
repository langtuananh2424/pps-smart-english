package com.pps.smartenglish.commerce.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateActivationLinkRequest(
        @NotNull(message = "{required}") Long productId,
        @NotNull(message = "{required}") @Min(value = 1, message = "{number_min}") Integer maxUses,
        @NotNull(message = "{required}") @Future(message = "{expires_in_future}") Instant expiresAt,
        @Size(max = 500, message = "{text_max}") String note) {}
