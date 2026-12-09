package com.pps.smartenglish.retention.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.retention.domain.NotificationGroup;
import com.pps.smartenglish.retention.dto.NotificationSettingView;
import com.pps.smartenglish.retention.service.NotificationSettingsService;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@LearnerApi
@RestController
@RequestMapping("/api/me/notification-settings")
class NotificationSettingsController {

    private final NotificationSettingsService settings;

    NotificationSettingsController(NotificationSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    List<NotificationSettingView> list(Authentication auth) {
        return settings.list(CurrentUser.id(auth));
    }

    @PutMapping
    List<NotificationSettingView> update(Authentication auth, @RequestBody JsonNode body) {
        if (!body.isObject() || body.size() != 2 || !body.path("group").isTextual()) {
            throw ApiException.validation("group", "Yêu cầu cần có nhóm thông báo và trạng thái bật/tắt");
        }
        if (!body.path("enabled").isBoolean()) {
            throw ApiException.validation("enabled", "Trạng thái bật/tắt không hợp lệ");
        }
        NotificationGroup group;
        try {
            group = NotificationGroup.valueOf(body.get("group").textValue());
        } catch (IllegalArgumentException e) {
            throw ApiException.validation("group", "Nhóm thông báo không hợp lệ");
        }
        return settings.update(CurrentUser.id(auth), group, body.get("enabled").booleanValue());
    }
}
