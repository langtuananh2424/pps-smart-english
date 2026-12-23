package com.pps.smartenglish.lms.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record ProgressRequest(
        @NotNull(message = "{required}") @PositiveOrZero(message = "{not_negative}") Integer positionSec,
        @NotNull(message = "{required}") @PositiveOrZero(message = "{not_negative}") Integer watchedDeltaSec) {}
