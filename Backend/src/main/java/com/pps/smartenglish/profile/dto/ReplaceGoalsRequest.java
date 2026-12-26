package com.pps.smartenglish.profile.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ReplaceGoalsRequest(
        @NotNull(message = "{goal_list_required}")
        @Size(max = 20, message = "{goal_list_max}")
        List<@Valid @NotNull(message = "{goal_item_required}") GoalInput> goals) {}
