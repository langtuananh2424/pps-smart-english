package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.domain.ClassSession;
import com.pps.smartenglish.classroom.dto.ClassDtos.WeeklySlot;
import com.pps.smartenglish.classroom.repository.ClassSessionRepository;
import com.pps.smartenglish.classroom.repository.TeacherRosterRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

/**
 * D-244: lịch tuần của lớp suy ra từ các buổi nhóm còn hiệu lực trong 28 ngày tới (không lưu lịch riêng). Một truy vấn
 * cho cả trang lớp; các bộ (thứ, giờ bắt đầu, giờ kết thúc theo giờ Việt Nam) trùng nhau gộp một.
 */
@Component
class ClassWeeklySlots {

    private static final Duration WINDOW = Duration.ofDays(28);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final Comparator<WeeklySlot> ORDER = Comparator.comparingInt(WeeklySlot::dayOfWeek)
            .thenComparing(WeeklySlot::start).thenComparing(WeeklySlot::end);

    private final ClassSessionRepository sessions;
    private final TeacherRosterRepository roster;
    private final Clock clock;

    ClassWeeklySlots(ClassSessionRepository sessions, TeacherRosterRepository roster, Clock clock) {
        this.sessions = sessions;
        this.roster = roster;
        this.clock = clock;
    }

    /** Lớp không có buổi nào thì không có khóa trong kết quả. */
    Map<Long, List<WeeklySlot>> of(List<ClassRoom> rooms) {
        Map<Long, List<WeeklySlot>> out = new HashMap<>();
        if (rooms.isEmpty()) {
            return out;
        }
        Instant now = clock.instant();
        Map<Long, Instant> notBefore = new HashMap<>();
        rooms.forEach(r -> notBefore.put(r.getId(), r.getStartsOn().atStartOfDay(ClassService.VN).toInstant()));
        Map<Long, TreeSet<WeeklySlot>> acc = new HashMap<>();
        for (ClassSession s : sessions.upcomingGroup(notBefore.keySet(), now, now.plus(WINDOW))) {
            if (s.getStartsAt().isBefore(notBefore.get(s.getClassId()))) {
                continue;
            }
            add(acc, s.getClassId(), s);
        }
        acc.forEach((id, set) -> out.put(id, List.copyOf(set)));
        return out;
    }

    /** D-245: cùng cách suy khung giờ nhưng theo người dạy (mọi buổi SCHEDULED của họ, nhóm lẫn kèm 1-1). */
    Map<Long, List<WeeklySlot>> ofTeachers(Collection<Long> userIds) {
        Map<Long, TreeSet<WeeklySlot>> acc = new HashMap<>();
        if (!userIds.isEmpty()) {
            Instant now = clock.instant();
            for (ClassSession s : roster.upcomingOf(userIds, now, now.plus(WINDOW))) {
                add(acc, s.getTaughtBy(), s);
            }
        }
        Map<Long, List<WeeklySlot>> out = new HashMap<>();
        acc.forEach((id, set) -> out.put(id, List.copyOf(set)));
        return out;
    }

    private static void add(Map<Long, TreeSet<WeeklySlot>> acc, Long key, ClassSession s) {
        ZonedDateTime start = s.getStartsAt().atZone(ClassService.VN);
        ZonedDateTime end = s.getEndsAt().atZone(ClassService.VN);
        acc.computeIfAbsent(key, k -> new TreeSet<>(ORDER))
                .add(new WeeklySlot(start.getDayOfWeek().getValue(), HH_MM.format(start), HH_MM.format(end)));
    }
}
