package com.pps.smartenglish.ai.reflexclip;

import com.pps.smartenglish.ai.reflexclip.ReflexClipService.RoundItem;
import com.pps.smartenglish.ai.reflexclip.ReflexClipService.View;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.web.PathId;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** D-247: tiến độ ba bước của Clip phản xạ trong lượt (chỉ chủ lượt): xem, nộp một vòng viết, đánh dấu đã tập nói một câu. */
@LearnerApi
@RestController
class ReflexClipController {

    record RoundRequest(List<RoundItem> answers) {}

    private final ReflexClipService clips;

    ReflexClipController(ReflexClipService clips) {
        this.clips = clips;
    }

    @GetMapping("/api/attempts/{id}/reflex-clip")
    View view(Authentication auth, @PathVariable String id) {
        return clips.view(CurrentUser.id(auth), attempt(id));
    }

    @PostMapping("/api/attempts/{id}/reflex-clip/rounds")
    View submitRound(Authentication auth, @PathVariable String id, @RequestBody RoundRequest req) {
        return clips.submitRound(CurrentUser.id(auth), attempt(id), req == null ? null : req.answers());
    }

    @PostMapping("/api/attempts/{id}/reflex-clip/rehearsals/{questionId}")
    View rehearse(Authentication auth, @PathVariable String id, @PathVariable String questionId) {
        return clips.rehearse(CurrentUser.id(auth), attempt(id), PathId.parse(questionId, "question_not_found", "Không tìm thấy câu hỏi"));
    }

    private static long attempt(String id) {
        return PathId.parse(id, "attempt_not_found", "Không tìm thấy lượt làm bài");
    }
}
