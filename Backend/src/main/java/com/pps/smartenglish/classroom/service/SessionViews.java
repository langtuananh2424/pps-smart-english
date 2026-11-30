package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassSession;
import com.pps.smartenglish.classroom.dto.SessionDtos.SessionView;
import com.pps.smartenglish.classroom.repository.AttendanceRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Dựng SessionView cho nhiều buổi bằng truy vấn gộp (điểm danh, tên người dạy), không N+1. */
@Component
class SessionViews {

    private final AttendanceRepository attendance;
    private final ClassRepository classRepo;

    SessionViews(AttendanceRepository attendance, ClassRepository classRepo) {
        this.attendance = attendance;
        this.classRepo = classRepo;
    }

    /** viewerId > 0: điền myStatus theo điểm danh của người đó; 0: nhân sự, marked = buổi đã có điểm danh. */
    List<SessionView> build(List<ClassSession> rows, long viewerId) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(ClassSession::getId).toList();
        Map<Long, String> mine = new HashMap<>();
        if (viewerId > 0) {
            attendance.ofUser(viewerId, ids).forEach(m -> mine.put(m.getSessionId(), m.getStatus()));
        }
        Map<Long, Boolean> marked = new HashMap<>();
        if (viewerId == 0) {
            attendance.findBySessionIdIn(ids).forEach(m -> marked.put(m.getSessionId(), true));
        }
        Map<Long, String> names = new HashMap<>();
        classRepo.people(rows.stream().map(ClassSession::getTaughtBy).distinct().toList()).forEach(r -> names.put(((Number) r[0]).longValue(), (String) r[1]));
        return rows.stream().map(s -> new SessionView(s.getId(), s.getClassId(), s.getKind(), s.getStudentId(), s.getMode(), s.getStartsAt(),
                s.getEndsAt(), s.getMeetingUrl(), s.getTaughtBy(), names.get(s.getTaughtBy()), s.getStatus(),
                marked.containsKey(s.getId()) || mine.containsKey(s.getId()), mine.get(s.getId()),
                s.getNote(), s.isChanged(), s.getPrevStartsAt(), s.getPrevEndsAt())).toList();
    }
}
