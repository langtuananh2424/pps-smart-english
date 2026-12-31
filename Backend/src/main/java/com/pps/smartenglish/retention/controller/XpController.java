package com.pps.smartenglish.retention.controller;

import com.pps.smartenglish.retention.dto.AttemptXpView;
import com.pps.smartenglish.retention.service.XpService;
import com.pps.smartenglish.shared.config.PostCommitTasks;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-RET-02, HV-GAME-01: màn kết quả và thẻ xem xong bài hỏi vừa được cộng bao nhiêu XP và vì sao. */
@LearnerApi
@RestController
@RequestMapping("/api/me/xp")
class XpController {

    private final XpService xp;

    private final PostCommitTasks tasks;

    XpController(XpService xp, PostCommitTasks tasks) {
        this.xp = xp;
        this.tasks = tasks;
    }

    @GetMapping("/attempts/{attemptId}")
    AttemptXpView byAttempt(@PathVariable long attemptId, Authentication auth) {
        long userId = CurrentUser.id(auth);
        tasks.awaitUser(userId); // XP cộng ở luồng nền
        return xp.earnedByAttempt(userId, attemptId);
    }

    /** Thẻ "Xem xong bài" báo +XP bài giảng (HV-GAME-01); xp = 0 khi chưa được cộng. */
    @GetMapping("/lessons/{lessonId}")
    Map<String, Integer> byLesson(@PathVariable long lessonId, Authentication auth) {
        long userId = CurrentUser.id(auth);
        tasks.awaitUser(userId);
        return Map.of("xp", xp.earnedByLesson(userId, lessonId));
    }

    /** Màn kết quả luyện từ (FR-LMS-08); web chỉ hỏi khi phiên là lần đầu xong bộ. */
    @GetMapping("/flashcard-sets/{setId}")
    Map<String, Integer> byFlashcardSet(@PathVariable long setId, Authentication auth) {
        long userId = CurrentUser.id(auth);
        tasks.awaitUser(userId);
        return Map.of("xp", xp.earnedByFlashcardSet(userId, setId));
    }
}
