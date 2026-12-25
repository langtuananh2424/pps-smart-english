package com.pps.smartenglish.lms.controller;

import com.pps.smartenglish.lms.dto.ProgressResponse;
import com.pps.smartenglish.lms.dto.StepStudyDtos.CheckRequest;
import com.pps.smartenglish.lms.dto.StepStudyDtos.QuestionState;
import com.pps.smartenglish.lms.dto.StepStudyDtos.Steps;
import com.pps.smartenglish.lms.service.LessonStepStudyService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.security.LearnerApi;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** FR-LMS-05. Đọc và chấm công khai cho bài học thử (quyền ở LessonGate); lưu tiến trình cần đăng nhập. */
@RestController
@RequestMapping("/api/lessons/{lessonId}/steps")
class LessonStepController {

    private final LessonStepStudyService study;

    LessonStepController(LessonStepStudyService study) {
        this.study = study;
    }

    @GetMapping
    Steps get(@PathVariable long lessonId, Authentication auth) {
        return study.get(lessonId, CurrentUser.idOrNull(auth));
    }

    @PostMapping("/{stepId}/check")
    QuestionState check(@PathVariable long lessonId, @PathVariable long stepId, Authentication auth,
                        @Valid @RequestBody CheckRequest req) {
        return study.check(lessonId, stepId, CurrentUser.idOrNull(auth), req);
    }

    @LearnerApi
    @PostMapping("/{stepId}/pass")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void pass(@PathVariable long lessonId, @PathVariable long stepId, Authentication auth) {
        study.pass(lessonId, stepId, CurrentUser.id(auth));
    }

    @LearnerApi
    @PostMapping("/complete")
    ProgressResponse complete(@PathVariable long lessonId, Authentication auth) {
        return study.complete(lessonId, CurrentUser.id(auth));
    }
}
