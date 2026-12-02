package com.pps.smartenglish.classroom.controller;

import com.pps.smartenglish.shared.security.AuthenticatedApi;
import com.pps.smartenglish.classroom.dto.SessionDtos.ScheduleItem;
import com.pps.smartenglish.classroom.service.ScheduleService;
import com.pps.smartenglish.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** D-180: lịch gộp của chính người gọi, và của mọi lớp OPEN cho giáo vụ (route admin cần class.manage trong SecurityConfig). */
@AuthenticatedApi
@RestController
class ScheduleController {

    private final ScheduleService schedule;

    ScheduleController(ScheduleService schedule) {
        this.schedule = schedule;
    }

    @GetMapping("/api/me/schedule")
    List<ScheduleItem> mine(Authentication auth, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return schedule.mine(CurrentUser.id(auth), from, to);
    }

    @GetMapping("/api/admin/classes/schedule")
    List<ScheduleItem> all(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                           @RequestParam(required = false) Long courseId, @RequestParam(required = false) Long classId) {
        return schedule.all(from, to, courseId, classId);
    }
}
