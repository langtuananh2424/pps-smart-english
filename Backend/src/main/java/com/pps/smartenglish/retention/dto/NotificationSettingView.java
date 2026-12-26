package com.pps.smartenglish.retention.dto;

import com.pps.smartenglish.retention.domain.NotificationGroup;

public record NotificationSettingView(NotificationGroup group, String label, boolean enabled) {}
