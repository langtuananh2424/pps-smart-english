package com.pps.smartenglish.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record GoalInput(
        Long courseId,
        @NotBlank(message = "{goal_type_required}") @Size(max = 100, message = "{text_max}") String targetType,
        @NotBlank(message = "{goal_value_required}") @Size(max = 100, message = "{text_max}") String targetValue,
        LocalDate targetDate) {}
