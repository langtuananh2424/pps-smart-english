package com.pps.smartenglish.classroom.dto;

import com.pps.smartenglish.classroom.dto.ClassDtos.WeeklySlot;
import java.util.List;

/** FR-CLS-09 (D-245): một dòng danh sách người dạy cho giáo vụ. */
public final class TeacherRosterDtos {

    private TeacherRosterDtos() {}

    /** Lớp OPEN người này đang phụ trách; role là TEACHER (chính) hoặc ASSISTANT (trợ giảng). */
    public record TeacherClass(Long classId, String name, String role) {}

    public record TeacherRow(Long userId, String displayName, String username, List<String> roles, List<TeacherClass> classes,
                             long sessionsThisWeek, List<WeeklySlot> weeklySlots) {}
}
