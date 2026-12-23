package com.pps.smartenglish.profile.dto;

import com.pps.smartenglish.profile.domain.SelfLevel;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Trường null = giữ nguyên. */
public record UpdateMeRequest(
        @Size(max = 100, message = "{display_name_max}")
        @Pattern(regexp = ".*\\S.*", message = "{display_name_blank}")
        String displayName,
        SelfLevel selfLevel) {}
