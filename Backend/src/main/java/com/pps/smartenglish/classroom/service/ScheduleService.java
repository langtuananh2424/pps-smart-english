package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.domain.ClassSession;
import com.pps.smartenglish.classroom.dto.SessionDtos.ScheduleItem;
import com.pps.smartenglish.classroom.dto.SessionDtos.SessionView;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.classroom.repository.ClassRepository;
import com.pps.smartenglish.classroom.repository.ClassSessionRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** D-180, FR-SES-01: lịch gộp nhiều lớp. Lớp phụ trách thấy mọi buổi; lớp đang học chỉ thấy buổi nhóm và buổi kèm của mình. */
@Service
public class ScheduleService {

    public static final int MAX_DAYS = 62; // tính cả hai đầu
    private static final int DEFAULT_AHEAD_DAYS = 13;

    private final ClassService classes;
    private final ClassRepository classRepo;
    private final ClassMemberRepository members;
    private final ClassSessionRepository sessions;
    private final SessionViews views;
    private final PermissionService permissions;

    ScheduleService(ClassService classes, ClassRepository classRepo, ClassMemberRepository members, ClassSessionRepository sessions,
                    SessionViews views, PermissionService permissions) {
        this.permissions = permissions;
        this.classes = classes;
        this.classRepo = classRepo;
        this.members = members;
        this.sessions = sessions;
        this.views = views;
    }

    @Transactional(readOnly = true)
    public List<ScheduleItem> mine(long userId, LocalDate from, LocalDate to) {
        Instant[] r = range(from, to);
        Set<Long> staffIds = new LinkedHashSet<>();
        classRepo.taughtBy(userId, classes.today()).forEach(c -> staffIds.add(c.getId()));
        // người vừa phụ trách vừa học cùng một lớp thì lấy góc nhìn nhân sự
        // D-186: mất learn.access thì không còn lịch của vai học viên
        List<Long> studentIds = !permissions.has(userId, ClassAccess.LEARN) ? List.<Long>of()
                : members.findByUserIdAndStatus(userId, ClassMember.ACTIVE).stream().map(ClassMember::getClassId)
                .filter(id -> !staffIds.contains(id)).toList();
        List<SessionView> out = new ArrayList<>();
        if (!staffIds.isEmpty()) {
            out.addAll(views.build(sessions.rangeIn(staffIds, r[0], r[1], 0), 0));
        }
        if (!studentIds.isEmpty()) {
            out.addAll(views.build(sessions.rangeIn(studentIds, r[0], r[1], userId), userId));
        }
        return decorate(out);
    }

    /** Mọi lớp OPEN (lọc theo khóa hoặc lớp nếu có). */
    @Transactional(readOnly = true)
    public List<ScheduleItem> all(LocalDate from, LocalDate to, Long courseId, Long classId) {
        Instant[] r = range(from, to);
        List<Long> ids = classRepo.openIds(courseId == null ? 0 : courseId, classId == null ? 0 : classId);
        if (ids.isEmpty()) {
            return List.of();
        }
        List<ClassSession> rows = sessions.rangeIn(ids, r[0], r[1], 0);
        return decorate(views.build(rows, 0));
    }

    /** Mặc định hôm nay đến +13 ngày; tối đa MAX_DAYS ngày. Trả [đầu, cuối) theo giờ Việt Nam. */
    private Instant[] range(LocalDate from, LocalDate to) {
        LocalDate f = from == null ? classes.today() : from;
        LocalDate t = to == null ? f.plusDays(DEFAULT_AHEAD_DAYS) : to;
        if (t.isBefore(f) || ChronoUnit.DAYS.between(f, t) > MAX_DAYS - 1) {
            throw ApiException.validation("to", "Khoảng ngày phải từ ngày bắt đầu và tối đa " + MAX_DAYS + " ngày");
        }
        return new Instant[] {f.atStartOfDay(ClassService.VN).toInstant(), t.plusDays(1).atStartOfDay(ClassService.VN).toInstant()};
    }

    /** Gắn tên lớp, tên khóa bằng hai truy vấn gộp rồi sắp theo giờ bắt đầu. */
    private List<ScheduleItem> decorate(List<SessionView> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, ClassRoom> rooms = new HashMap<>();
        classRepo.findAllById(rows.stream().map(SessionView::classId).distinct().toList()).forEach(c -> rooms.put(c.getId(), c));
        Map<Long, String> titles = new HashMap<>();
        classRepo.courseTitles(rooms.values().stream().map(ClassRoom::getCourseId).distinct().toList())
                .forEach(x -> titles.put(((Number) x[0]).longValue(), (String) x[1]));
        return rows.stream().sorted(Comparator.comparing(SessionView::startsAt).thenComparing(SessionView::id)).map(v -> {
            ClassRoom c = rooms.get(v.classId());
            return ScheduleItem.of(v, c.getName(), titles.get(c.getCourseId()));
        }).toList();
    }
}
