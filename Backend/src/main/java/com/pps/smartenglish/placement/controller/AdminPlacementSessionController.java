package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionAttempt;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRoom;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRow;
import com.pps.smartenglish.placement.service.AdminPlacementSessionService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** D-263: ca thi. Xem: cms.manage, placement.grade, student.view; ghi: cms.manage (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/placement/sessions")
class AdminPlacementSessionController {

    private final AdminPlacementSessionService service;

    AdminPlacementSessionController(AdminPlacementSessionService service) {
        this.service = service;
    }

    @GetMapping
    CursorPage<SessionRow> list(Authentication auth, @RequestParam(required = false) String q,
                                @RequestParam(required = false) String page, @RequestParam(required = false) String limit) {
        return service.list(CurrentUser.id(auth), q, page, limit);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SessionRow create(Authentication auth, @Valid @RequestBody SessionInput body) {
        return service.create(CurrentUser.id(auth), body);
    }

    @GetMapping("/{id}")
    SessionRow get(Authentication auth, @PathVariable String id) {
        return service.get(CurrentUser.id(auth), id(id));
    }

    @PutMapping("/{id}")
    SessionRow update(Authentication auth, @PathVariable String id, @Valid @RequestBody SessionInput body) {
        return service.update(CurrentUser.id(auth), id(id), body);
    }

    @GetMapping("/{id}/attempts")
    CursorPage<SessionAttempt> attempts(@PathVariable String id, @RequestParam(required = false) String page,
                                        @RequestParam(required = false) String limit) {
        return service.attempts(id(id), page, limit);
    }

    @PostMapping("/{id}/close")
    SessionRow close(Authentication auth, @PathVariable String id) {
        return service.close(CurrentUser.id(auth), id(id));
    }

    @PatchMapping("/{id}/room")
    SessionRow room(Authentication auth, @PathVariable String id, @Valid @RequestBody SessionRoom body) {
        return service.changeRoom(CurrentUser.id(auth), id(id), body.roomUrl());
    }

    private static long id(String raw) {
        return PathId.parse(raw, "placement_session_not_found");
    }
}
