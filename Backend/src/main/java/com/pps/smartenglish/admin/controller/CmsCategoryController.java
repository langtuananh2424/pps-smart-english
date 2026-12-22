package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.catalog.dto.CategoryDtos.CategoryView;
import com.pps.smartenglish.catalog.dto.CategoryDtos.CreateCategory;
import com.pps.smartenglish.catalog.dto.CategoryDtos.PatchCategory;
import com.pps.smartenglish.catalog.service.CmsCategoryService;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** D-228, FR-ADM-01: danh mục khóa. Quyền cms.content như phần soạn khóa (SecurityConfig, /api/admin/cms/**). */
@RestController
@RequestMapping("/api/admin/cms/course-categories")
class CmsCategoryController {

    private static final String NOT_FOUND = "category_not_found";

    private final CmsCategoryService service;

    CmsCategoryController(CmsCategoryService service) {
        this.service = service;
    }

    @GetMapping
    List<CategoryView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CategoryView create(@Valid @RequestBody CreateCategory req) {
        return service.create(req);
    }

    @PatchMapping("/{id}")
    CategoryView patch(@PathVariable String id, @Valid @RequestBody PatchCategory req) {
        return service.patch(PathId.parse(id, NOT_FOUND, "Không tìm thấy danh mục"), req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        service.delete(PathId.parse(id, NOT_FOUND, "Không tìm thấy danh mục"));
    }
}
