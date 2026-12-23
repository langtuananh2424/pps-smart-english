package com.pps.smartenglish.classroom.controller;

import com.pps.smartenglish.classroom.dto.TeacherRosterDtos.TeacherRow;
import com.pps.smartenglish.classroom.service.TeacherRosterService;
import com.pps.smartenglish.shared.web.CursorPage;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-CLS-09: danh sách người dạy cho giáo vụ; cùng nhóm route /api/admin/classes nên cần class.manage (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/classes/teachers")
class AdminTeacherRosterController {

    private final TeacherRosterService roster;

    AdminTeacherRosterController(TeacherRosterService roster) {
        this.roster = roster;
    }

    @GetMapping
    CursorPage<TeacherRow> list(@RequestParam(required = false) String q, @RequestParam(required = false) String role,
                                @RequestParam(required = false) String page, @RequestParam(required = false) String limit) {
        return roster.roster(q, role, page, limit);
    }
}
