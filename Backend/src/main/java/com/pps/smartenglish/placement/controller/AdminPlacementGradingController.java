package com.pps.smartenglish.placement.controller;

import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradeInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingDetail;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingRow;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.RoomInput;
import com.pps.smartenglish.placement.service.PlacementGradingService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** D-262: chấm đầu vào, quyền placement.grade (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/placement/grading")
class AdminPlacementGradingController {

    private final PlacementGradingService service;

    AdminPlacementGradingController(PlacementGradingService service) {
        this.service = service;
    }

    @GetMapping
    CursorPage<GradingRow> list(Authentication auth, @RequestParam(required = false) String sessionId,
                                @RequestParam(required = false) String skill, @RequestParam(required = false) String status,
                                @RequestParam(required = false) String page, @RequestParam(required = false) String limit) {
        return service.list(CurrentUser.id(auth), sessionId, skill, status, page, limit);
    }

    @GetMapping("/{id}")
    GradingDetail detail(Authentication auth, @PathVariable String id) {
        return service.detail(CurrentUser.id(auth), id(id));
    }

    @PostMapping("/{id}/claim")
    GradingDetail claim(Authentication auth, @PathVariable String id) {
        return service.claim(CurrentUser.id(auth), id(id), PlacementManualGrade.WRITING);
    }

    @PostMapping("/{id}/release")
    GradingDetail release(Authentication auth, @PathVariable String id) {
        return service.release(CurrentUser.id(auth), id(id), PlacementManualGrade.WRITING);
    }

    @PutMapping("/{id}/writing")
    GradingDetail gradeWriting(Authentication auth, @PathVariable String id, @Valid @RequestBody GradeInput body) {
        return service.grade(CurrentUser.id(auth), id(id), PlacementManualGrade.WRITING, body);
    }

    @PostMapping("/{id}/speaking/claim")
    GradingDetail claimSpeaking(Authentication auth, @PathVariable String id) {
        return service.claim(CurrentUser.id(auth), id(id), PlacementManualGrade.SPEAKING);
    }

    @PostMapping("/{id}/speaking/release")
    GradingDetail releaseSpeaking(Authentication auth, @PathVariable String id) {
        return service.release(CurrentUser.id(auth), id(id), PlacementManualGrade.SPEAKING);
    }

    @PostMapping("/{id}/speaking/invite")
    GradingDetail invite(Authentication auth, @PathVariable String id, @RequestBody(required = false) RoomInput body) {
        return service.invite(CurrentUser.id(auth), id(id), body == null ? null : body.roomUrl());
    }

    @PostMapping("/{id}/speaking/decline")
    GradingDetail decline(Authentication auth, @PathVariable String id) {
        return service.decline(CurrentUser.id(auth), id(id));
    }

    @PostMapping("/{id}/speaking/absent")
    GradingDetail absent(Authentication auth, @PathVariable String id) {
        return service.absent(CurrentUser.id(auth), id(id));
    }

    @PutMapping("/{id}/speaking")
    GradingDetail gradeSpeaking(Authentication auth, @PathVariable String id, @Valid @RequestBody GradeInput body) {
        return service.grade(CurrentUser.id(auth), id(id), PlacementManualGrade.SPEAKING, body);
    }

    private static long id(String raw) {
        return PathId.parse(raw, "attempt_not_found");
    }
}
