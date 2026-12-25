package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRoom;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.SessionRow;
import com.pps.smartenglish.placement.service.AdminPlacementSessionService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/** D-262: ca thi. Xem: cms.manage, placement.grade, student.view; ghi: cms.manage (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/placement/sessions")
class AdminPlacementSessionController {

    private final AdminPlacementSessionService service;

    AdminPlacementSessionController(AdminPlacementSessionService service) {
        this.service = service;
    }

    @GetMapping
    CursorPage<SessionRow> list(@RequestParam(required = false) String scope, @RequestParam(required = false) String page,
                                @RequestParam(required = false) String limit) {
        return service.list(scope, page, limit);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SessionRow create(Authentication auth, @Valid @RequestBody SessionInput body) {
        return service.create(CurrentUser.id(auth), body);
    }

    @PutMapping("/{id}")
    SessionRow update(@PathVariable String id, @Valid @RequestBody SessionInput body) {
        return service.update(id(id), body);
    }

    @PatchMapping("/{id}/room")
    SessionRow room(@PathVariable String id, @Valid @RequestBody SessionRoom body) {
        return service.changeRoom(id(id), body.roomUrl());
    }

    @PostMapping("/{id}/cancel")
    SessionRow cancel(@PathVariable String id) {
        return service.cancel(id(id));
    }

    @DeleteMapping("/{id}/attempts/{attemptId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeAttempt(@PathVariable String id, @PathVariable String attemptId) {
        service.removeAttempt(id(id), PathId.parse(attemptId, "attempt_not_found"));
    }

    private static long id(String raw) {
        return PathId.parse(raw, "placement_session_not_found");
    }
}
