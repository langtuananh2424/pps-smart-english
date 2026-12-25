package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.placement.dto.AdminPlacementDtos.LinkOption;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultDetail;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.ResultRow;
import com.pps.smartenglish.placement.dto.AdminPlacementDtos.TestOption;
import com.pps.smartenglish.placement.service.AdminPlacementResultService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-ADM-06, D-262: quyền student.view hoặc placement.grade (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/placement/results")
class AdminPlacementResultController {

    private final AdminPlacementResultService service;

    AdminPlacementResultController(AdminPlacementResultService service) {
        this.service = service;
    }

    @GetMapping
    CursorPage<ResultRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) String testId,
                               @RequestParam(required = false) String sessionId, @RequestParam(required = false) String linkId,
                               @RequestParam(required = false) String status, @RequestParam(required = false) String page,
                               @RequestParam(required = false) String limit, @RequestParam(required = false) String cursor) {
        return service.search(q, testId, sessionId, linkId, status, page, limit, cursor);
    }

    @GetMapping("/tests")
    List<TestOption> tests() {
        return service.tests();
    }

    @GetMapping("/links")
    List<LinkOption> links() {
        return service.links();
    }

    @GetMapping("/{id}")
    ResultDetail detail(Authentication auth, @PathVariable String id) {
        return service.detail(PathId.parse(id, "attempt_not_found"), CurrentUser.id(auth));
    }
}
