package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassSession;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.classroom.repository.ClassSessionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import javax.sql.DataSource;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.TreeSet;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * D-180: chặn trùng giờ, đúng cả khi đồng thời nhờ khóa dòng users. Người dạy luôn được kiểm; buổi kèm 1-1 kiểm thêm học viên;
 * buổi nhóm kiểm thêm buổi kèm 1-1 của mọi học viên ACTIVE trong lớp. Buổi hủy không tính, chạm ranh không trùng.
 */
@Component
class SessionOverlapGuard {

    private static final PageRequest FIRST = PageRequest.of(0, 1);

    private final ClassSessionRepository sessions;
    private final ClassRepository classRepo;
    private final ClassMemberRepository members;
    private final ClassAccess access;
    private final boolean postgres;

    SessionOverlapGuard(DataSource ds, ClassSessionRepository sessions, ClassRepository classRepo, ClassMemberRepository members, ClassAccess access) {
        this.sessions = sessions;
        this.classRepo = classRepo;
        this.members = members;
        this.access = access;
        try (var c = ds.getConnection()) {
            this.postgres = c.getMetaData().getDatabaseProductName().toLowerCase().contains("postgres");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** studentId: buổi kèm 1-1; groupClassId: buổi nhóm của lớp đó (một trong hai, hoặc cả hai null). excludeId = 0 cho buổi mới. */
    void check(long callerId, long teacherId, Long studentId, Long groupClassId, Instant start, Instant end, long excludeId) {
        // khóa trước khi kiểm, giữ đến hết transaction tạo/đổi buổi; id tăng dần để không deadlock
        var ids = new TreeSet<Long>();
        ids.add(teacherId);
        if (studentId != null) {
            ids.add(studentId);
        }
        if (groupClassId != null) {
            members.findByClassIdAndStatus(groupClassId, ClassMember.ACTIVE).forEach(m -> ids.add(m.getUserId()));
        }
        // PostgreSQL: FOR NO KEY UPDATE không chặn insert có FK tới users (thông báo, điểm danh); H2 chỉ có FOR UPDATE
        if (postgres) {
            classRepo.lockUsersNoKey(ids);
        } else {
            classRepo.lockUsers(ids);
        }
        List<ClassSession> hit = sessions.overlapsOfTeacher(teacherId, start, end, excludeId, FIRST);
        if (hit.isEmpty() && studentId != null) {
            hit = sessions.overlapsOfStudent(studentId, start, end, excludeId, FIRST);
        }
        if (hit.isEmpty() && groupClassId != null) {
            hit = sessions.overlapsTutoringOfClass(groupClassId, start, end, excludeId, FIRST);
        }
        if (!hit.isEmpty()) {
            throw conflict(callerId, hit.get(0));
        }
    }

    /** Tên lớp chỉ lộ cho giáo vụ hoặc nhân sự của lớp chứa buổi trùng (lớp khác thì null). */
    private ApiException conflict(long callerId, ClassSession c) {
        String className = access.isManagerOrStaff(callerId, c.getClassId())
                ? classRepo.findById(c.getClassId()).map(r -> r.getName()).orElse(null) : null;
        var details = new HashMap<String, Object>();
        details.put("conflictSessionId", c.getId());
        details.put("className", className);
        details.put("startsAt", c.getStartsAt().toString());
        details.put("endsAt", c.getEndsAt().toString());
        return new ApiException(HttpStatus.CONFLICT, "session_overlap", "Trùng giờ với một buổi học khác", details, null);
    }
}
