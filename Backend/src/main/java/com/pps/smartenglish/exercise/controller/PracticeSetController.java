package com.pps.smartenglish.exercise.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.LearnerItem;
import com.pps.smartenglish.exercise.service.PracticeSetService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.PathId;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-EX-07, D-187: học viên xem đề luyện tập của khóa; bắt đầu làm bằng POST /api/banks/{id}/attempts kèm courseId. */
@LearnerApi
@RestController
@RequestMapping("/api/me")
class PracticeSetController {

    private final PracticeSetService sets;

    PracticeSetController(PracticeSetService sets) {
        this.sets = sets;
    }

    @GetMapping("/courses/{courseId}/practice-sets")
    List<LearnerItem> list(@PathVariable String courseId, @RequestParam(required = false) String skill,
                           @RequestParam(required = false) Long topicId, Authentication auth) {
        return sets.list(CurrentUser.id(auth), PathId.parse(courseId, "course_not_found", "Không tìm thấy khóa học"), skill, topicId);
    }
}
