package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassStaff;
import com.pps.smartenglish.classroom.dto.ClassDtos.WeeklySlot;
import com.pps.smartenglish.classroom.dto.TeacherRosterDtos.TeacherClass;
import com.pps.smartenglish.classroom.dto.TeacherRosterDtos.TeacherRow;
import com.pps.smartenglish.classroom.repository.TeacherRosterRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-CLS-09 (D-245): danh sách giáo viên, trợ giảng cho giáo vụ; chỉ đọc. Một trang gồm 5 truy vấn gộp, không N+1. */
@Service
public class TeacherRosterService {

    private final TeacherRosterRepository repo;
    private final ClassWeeklySlots slots;
    private final Clock clock;

    TeacherRosterService(TeacherRosterRepository repo, ClassWeeklySlots slots, Clock clock) {
        this.repo = repo;
        this.slots = slots;
        this.clock = clock;
    }

    /** Luôn theo số trang (sắp theo tổng hợp nên không có con trỏ); role rỗng = cả hai vai. */
    @Transactional(readOnly = true)
    public CursorPage<TeacherRow> roster(String q, String role, String page, String limit) {
        List<String> roles = roles(role);
        var at = ListPage.of(page == null || page.isBlank() ? "1" : page, limit, null, ClassService.DEFAULT_LIMIT, ClassService.MAX_LIMIT);
        String like = LikePattern.contains(q);
        var today = LocalDate.now(clock.withZone(ClassService.VN));
        Instant weekFrom = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(ClassService.VN).toInstant();
        Instant weekTo = weekFrom.atZone(ClassService.VN).plusDays(7).toInstant();
        var rows = repo.page(roles, like, weekFrom, weekTo, at.fetch(), at.offset());
        return at.result(rows, r -> "", () -> repo.count(roles, like), kept -> rows(kept, today));
    }

    private static List<String> roles(String role) {
        String r = role == null ? "" : role.strip().toUpperCase();
        if (r.isEmpty()) {
            return List.of(ClassStaff.TEACHER, ClassStaff.ASSISTANT);
        }
        if (!ClassStaff.TEACHER.equals(r) && !ClassStaff.ASSISTANT.equals(r)) {
            throw ApiException.validation("role", "Chỉ nhận TEACHER hoặc ASSISTANT");
        }
        return List.of(r);
    }

    private List<TeacherRow> rows(List<Object[]> page, LocalDate today) {
        if (page.isEmpty()) {
            return List.of();
        }
        List<Long> ids = page.stream().map(r -> ((Number) r[0]).longValue()).toList();
        Map<Long, List<String>> roles = new HashMap<>();
        repo.rolesOf(ids).forEach(r -> roles.computeIfAbsent(((Number) r[0]).longValue(), k -> new ArrayList<>()).add((String) r[1]));
        Map<Long, List<TeacherClass>> classes = new HashMap<>();
        repo.liveClasses(ids, today).forEach(r -> classes.computeIfAbsent(((Number) r[0]).longValue(), k -> new ArrayList<>())
                .add(new TeacherClass(((Number) r[1]).longValue(), (String) r[2], (String) r[3])));
        Map<Long, List<WeeklySlot>> weekly = slots.ofTeachers(ids);
        return page.stream().map(r -> {
            long id = ((Number) r[0]).longValue();
            String username = (String) r[2];
            String name = r[1] == null ? username : (String) r[1];
            return new TeacherRow(id, name, username, roles.getOrDefault(id, List.of()), classes.getOrDefault(id, List.of()),
                    ((Number) r[3]).longValue(), weekly.getOrDefault(id, List.of()));
        }).toList();
    }
}
