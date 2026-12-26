package com.pps.smartenglish.support.controller;

import com.pps.smartenglish.support.dto.TicketDtos.Info;
import com.pps.smartenglish.support.service.SupportSettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** D-128 mục 3: khách chưa đăng nhập dùng Zalo/hotline, nên kênh liên hệ và giờ trực là công khai (permitAll ở SecurityConfig). */
@RestController
class SupportContactController {

    private final SupportSettingsService settings;

    SupportContactController(SupportSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping("/api/support/contact")
    Info contact() {
        return settings.info();
    }
}
