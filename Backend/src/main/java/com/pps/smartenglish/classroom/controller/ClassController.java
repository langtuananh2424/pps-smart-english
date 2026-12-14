package com.pps.smartenglish.classroom.controller;

import com.pps.smartenglish.shared.security.LearnerApi;
import com.pps.smartenglish.shared.security.AuthenticatedApi;
import com.pps.smartenglish.classroom.dto.ClassDtos.ClassDetail;
import com.pps.smartenglish.classroom.dto.ClassDtos.ClassView;
import com.pps.smartenglish.classroom.dto.ClassDtos.MyWaiting;
import com.pps.smartenglish.classroom.dto.SessionDtos.AttendanceSummary;
import com.pps.smartenglish.classroom.service.AttendanceService;
import com.pps.smartenglish.classroom.service.ClassReadService;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.PathId;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** FR-CLS-01..04 phía giáo viên, trợ giảng, học viên: chỉ đọc lớp của chính mình (NFR-SEC-05). */
@AuthenticatedApi
@RestController
class ClassController {

    private static final String CLASS_NF = "class_not_found";
    private static final String CLASS_NF_MSG = "Không tìm thấy lớp";

    private final ClassReadService service;
    private final AttendanceService attendance;

    ClassController(ClassReadService service, AttendanceService attendance) {
        this.service = service;
        this.attendance = attendance;
    }

    @GetMapping("/api/teaching/classes")
    List<ClassView> teaching(Authentication auth) {
        return service.teaching(CurrentUser.id(auth));
    }

    @LearnerApi
    @GetMapping("/api/me/classes")
    List<ClassView> mine(Authentication auth) {
        return service.attending(CurrentUser.id(auth));
    }

    @LearnerApi
    @GetMapping("/api/me/classes/waiting")
    List<MyWaiting> waiting(Authentication auth) {
        return service.waiting(CurrentUser.id(auth));
    }

    @LearnerApi
    @GetMapping("/api/classes/{id}/attendance/me")
    AttendanceSummary attendanceMe(Authentication auth, @PathVariable String id) {
        return attendance.mine(CurrentUser.id(auth), PathId.parse(id, CLASS_NF, CLASS_NF_MSG));
    }

    @GetMapping("/api/classes/{id}")
    ClassDetail get(Authentication auth, @PathVariable String id) {
        return service.detail(CurrentUser.id(auth), PathId.parse(id, "class_not_found", "Không tìm thấy lớp"));
    }
}
