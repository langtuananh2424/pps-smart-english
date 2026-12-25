package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.catalog.steps.CmsLessonSteps;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/cms/lessons/{lessonId}/steps")
class CmsLessonStepsController {
    private final CmsLessonSteps steps;

    CmsLessonStepsController(CmsLessonSteps steps) {
        this.steps = steps;
    }

    @GetMapping
    CmsLessonSteps.View get(@PathVariable long lessonId) {
        return steps.get(lessonId);
    }

    @PutMapping
    CmsLessonSteps.View replace(@PathVariable long lessonId, @Valid @RequestBody CmsLessonSteps.Replace request) {
        return steps.replace(lessonId, request);
    }
}
