package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.exercise.dto.PracticeSetDtos.CmsItem;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Create;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Detail;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Patch;
import com.pps.smartenglish.exercise.service.CmsPracticeSetService;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * FR-EX-07, D-187: CMS đề luyện tập (quyền cms.content, SecurityConfig). Soạn câu, nhóm câu, xuất bản dùng
 * /banks/{id}/... của CmsQuestionController.
 */
@RestController
@RequestMapping("/api/admin/cms/practice-sets")
class CmsPracticeSetController {

    private final CmsPracticeSetService sets;

    CmsPracticeSetController(CmsPracticeSetService sets) {
        this.sets = sets;
    }

    @GetMapping
    CursorPage<CmsItem> list(@RequestParam(required = false) String q, @RequestParam(required = false) String skill,
                             @RequestParam(required = false) Long courseId, @RequestParam(required = false) String status,
                             @RequestParam(required = false) String page, @RequestParam(required = false) String limit,
                             @RequestParam(required = false) String cursor) {
        return sets.list(q, skill, courseId, status, page, limit, cursor);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Detail create(@Valid @RequestBody Create req) {
        return sets.create(req);
    }

    @GetMapping("/{id}")
    Detail get(@PathVariable String id) {
        return sets.get(id(id));
    }

    @PatchMapping("/{id}")
    Detail patch(@PathVariable String id, @Valid @RequestBody Patch req) {
        return sets.patch(id(id), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        sets.delete(id(id));
    }

    private static long id(String raw) {
        return PathId.parse(raw, "practice_set_not_found", "Không tìm thấy đề luyện tập");
    }
}
