package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.placement.dto.PlacementDtos.LevelCourseView;
import com.pps.smartenglish.placement.dto.PlacementDtos.LevelRuleView;
import com.pps.smartenglish.placement.dto.PlacementDtos.ReplaceLevelCourses;
import com.pps.smartenglish.placement.dto.PlacementDtos.ReplaceLevelRules;
import com.pps.smartenglish.placement.service.CmsPlacementLevelService;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/cms/placement")
class CmsPlacementLevelController {
    private final CmsPlacementLevelService levels;

    CmsPlacementLevelController(CmsPlacementLevelService levels) {
        this.levels = levels;
    }

    @GetMapping("/banks/{id}/level-rules")
    List<LevelRuleView> levelRules(@PathVariable String id) {
        return levels.levelRules(PathId.parse(id, "bank_not_found"));
    }

    @PutMapping("/banks/{id}/level-rules")
    List<LevelRuleView> replaceLevelRules(@PathVariable String id, @Valid @RequestBody ReplaceLevelRules req) {
        return levels.replaceLevelRules(PathId.parse(id, "bank_not_found"), req.rules());
    }

    @GetMapping("/level-rules")
    List<LevelRuleView> sharedLevelRules() {
        return levels.sharedLevelRules();
    }

    @PutMapping("/level-rules")
    List<LevelRuleView> replaceSharedLevelRules(@Valid @RequestBody ReplaceLevelRules req) {
        return levels.replaceSharedLevelRules(req.rules());
    }

    @GetMapping("/level-courses")
    List<LevelCourseView> levelCourses() {
        return levels.levelCourses();
    }

    @PutMapping("/level-courses")
    List<LevelCourseView> replaceLevelCourses(@Valid @RequestBody ReplaceLevelCourses req) {
        return levels.replaceLevelCourses(req.courses());
    }
}
