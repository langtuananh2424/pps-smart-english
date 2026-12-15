package com.pps.smartenglish.retention.controller;

import com.pps.smartenglish.retention.dto.LeaderboardDtos.LeaderboardResponse;
import com.pps.smartenglish.retention.dto.LeaderboardDtos.VisibilityRequest;
import com.pps.smartenglish.retention.service.LeaderboardService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** HV-GAME-08: bảng xếp hạng XP tuần và tùy chọn ẩn tên của chính học viên. */
@LearnerApi
@RestController
@RequestMapping("/api/me/leaderboard")
class LeaderboardController {

    private final LeaderboardService leaderboard;

    LeaderboardController(LeaderboardService leaderboard) {
        this.leaderboard = leaderboard;
    }

    @GetMapping
    LeaderboardResponse get(@RequestParam(defaultValue = "ALL") String scope, @RequestParam(required = false) Long classId,
                            Authentication auth) {
        return leaderboard.weekly(CurrentUser.id(auth), scope, classId);
    }

    @PutMapping("/visibility")
    ResponseEntity<Void> visibility(@Valid @RequestBody VisibilityRequest body, Authentication auth) {
        leaderboard.setHidden(CurrentUser.id(auth), body.hidden());
        return ResponseEntity.noContent().build();
    }
}
