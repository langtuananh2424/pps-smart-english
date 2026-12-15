package com.pps.smartenglish.retention.controller;

import com.pps.smartenglish.retention.dto.BadgeDtos.BadgesResponse;
import com.pps.smartenglish.retention.service.badge.BadgeService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HV-GAME-07: huy hiệu của chính học viên đang đăng nhập (không nhận userId từ request). */
@LearnerApi
@RestController
@RequestMapping("/api/me/badges")
class BadgeController {

    private final BadgeService badges;

    BadgeController(BadgeService badges) {
        this.badges = badges;
    }

    @GetMapping
    BadgesResponse list(Authentication auth) {
        return badges.list(CurrentUser.id(auth));
    }

    /** Đã xem hộp chúc mừng: đánh dấu mọi huy hiệu mới là đã xem. */
    @PostMapping("/seen")
    ResponseEntity<Void> seen(Authentication auth) {
        badges.markSeen(CurrentUser.id(auth));
        return ResponseEntity.noContent().build();
    }
}
