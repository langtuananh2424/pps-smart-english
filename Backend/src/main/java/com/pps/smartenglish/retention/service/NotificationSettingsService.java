package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.domain.NotificationGroup;
import com.pps.smartenglish.retention.dto.NotificationSettingView;
import com.pps.smartenglish.retention.repository.NotificationSettingsRepository;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationSettingsService {

    private final NotificationSettingsRepository settings;

    NotificationSettingsService(NotificationSettingsRepository settings) {
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public List<NotificationSettingView> list(long userId) {
        var disabled = settings.disabledGroups(userId);
        return Arrays.stream(NotificationGroup.values())
                .map(group -> new NotificationSettingView(group, group.label(), !disabled.contains(group.name())))
                .toList();
    }

    @Transactional
    public List<NotificationSettingView> update(long userId, NotificationGroup group, boolean enabled) {
        if (enabled) {
            settings.enable(userId, group);
        } else {
            settings.disable(userId, group);
        }
        return list(userId);
    }
}
