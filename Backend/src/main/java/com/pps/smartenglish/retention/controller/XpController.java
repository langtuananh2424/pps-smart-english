package com.pps.smartenglish.retention.controller;

import com.pps.smartenglish.retention.dto.AttemptXpView;
import com.pps.smartenglish.retention.service.XpService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-RET-02, HV-GAME-01: màn kết quả hỏi lượt vừa nộp được cộng bao nhiêu XP và vì sao. */
@LearnerApi
@RestController
@RequestMapping("/api/me/xp")
class XpController {

    private final XpService xp;

    XpController(XpService xp) {
        this.xp = xp;
    }

    @GetMapping("/attempts/{attemptId}")
    AttemptXpView byAttempt(@PathVariable long attemptId, Authentication auth) {
        return xp.earnedByAttempt(CurrentUser.id(auth), attemptId);
    }
}
