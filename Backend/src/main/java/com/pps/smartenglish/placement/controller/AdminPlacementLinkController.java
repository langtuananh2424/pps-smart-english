package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.CreateLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.CreatedLink;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.LinkAttempt;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.LinkRow;
import com.pps.smartenglish.placement.service.AdminPlacementLinkService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** D-262: link làm bài, quyền cms.manage (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/placement/links")
class AdminPlacementLinkController {

    private final AdminPlacementLinkService service;

    AdminPlacementLinkController(AdminPlacementLinkService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedLink create(Authentication auth, @Valid @RequestBody CreateLink body) {
        return service.create(CurrentUser.id(auth), body);
    }

    @GetMapping
    CursorPage<LinkRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) String page,
                             @RequestParam(required = false) String limit) {
        return service.list(q, page, limit);
    }

    @GetMapping("/{id}")
    LinkRow get(@PathVariable String id) {
        return service.get(id(id));
    }

    @GetMapping("/{id}/attempts")
    CursorPage<LinkAttempt> attempts(@PathVariable String id, @RequestParam(required = false) String page,
                                   @RequestParam(required = false) String limit) {
        return service.attempts(id(id), page, limit);
    }

    @PostMapping("/{id}/revoke")
    LinkRow revoke(@PathVariable String id) {
        return service.revoke(id(id));
    }

    private static long id(String raw) {
        return PathId.parse(raw, "placement_link_not_found");
    }
}
