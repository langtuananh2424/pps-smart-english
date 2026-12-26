package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.ClassSession;
import com.pps.smartenglish.classroom.domain.ClassSettings;
import com.pps.smartenglish.classroom.dto.SessionDtos.SettingsView;
import com.pps.smartenglish.classroom.dto.SessionDtos.UpdateSettings;
import com.pps.smartenglish.classroom.repository.ClassSessionRepository;
import com.pps.smartenglish.classroom.domain.ClassStaff;
import com.pps.smartenglish.classroom.repository.ClassReportRepository;
import com.pps.smartenglish.classroom.repository.ClassStaffRepository;
import com.pps.smartenglish.classroom.repository.ClassSettingsRepository;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-SES-03, D-124, D-181: nhắc học viên và người dạy (taughtBy) trước giờ học theo số phút admin cài. Mỗi buổi được nhận bằng một UPDATE có điều kiện
 * (claimReminder) nên nhiều instance chạy job cùng lúc vẫn nhắc đúng một lần; đổi giờ thì buổi được nhắc lại.
 */
@Service
public class SessionReminderService {

    private final ClassSettingsRepository settings;
    private final ClassSessionRepository sessions;
    private final ClassSessionService sessionService;
    private final ClassService classes;
    private final NotificationService notifications;
    private final ClassReportRepository reports;
    private final ClassStaffRepository staff;
    private final TransactionTemplate tx;
    private final AuditRecorder audit;

    private static final Logger log = LoggerFactory.getLogger(SessionReminderService.class);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM").withZone(ClassService.VN);

    SessionReminderService(ClassSettingsRepository settings, ClassSessionRepository sessions, ClassSessionService sessionService,
                           ClassService classes, NotificationService notifications, ClassReportRepository reports, ClassStaffRepository staff,
                           TransactionTemplate tx, AuditRecorder audit) {
        this.settings = settings;
        this.sessions = sessions;
        this.sessionService = sessionService;
        this.classes = classes;
        this.notifications = notifications;
        this.reports = reports;
        this.staff = staff;
        this.tx = tx;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public SettingsView settings() {
        var row = settings.findById(1).orElseThrow();
        return view(row);
    }

    @Transactional
    public SettingsView update(UpdateSettings req) {
        var row = settings.findById(1).orElseThrow();
        var before = view(row);
        row.setReminderMinutes(req.reminderMinutes());
        if (req.assignmentReminderHours() != null) {
            row.setAssignmentReminderHours(req.assignmentReminderHours());
        }
        if (req.allowReassignCompleted() != null) { // payload cũ không có trường này: giữ giá trị hiện tại
            row.setAllowReassignCompleted(req.allowReassignCompleted());
        }
        settings.saveAndFlush(row);
        var after = view(row);
        audit.record("CLASS_SETTINGS_UPDATE", "CLASS_SETTINGS", 1, before, after);
        return after;
    }

    private static SettingsView view(ClassSettings row) {
        return new SettingsView(row.getReminderMinutes(), row.getAssignmentReminderHours(), row.isAllowReassignCompleted());
    }

    /** Gửi nhắc cho các buổi bắt đầu trong khoảng mốc nhắc. Trả số buổi đã nhắc. */
    public int sendDue() {
        Instant now = classes.now();
        Instant until = now.plus(Duration.ofMinutes(settings.findById(1).orElseThrow().getReminderMinutes()));
        var due = sessions.dueForReminder(now, until);
        if (due.isEmpty()) {
            return 0;
        }
        var live = staff.findByClassIdInAndRevokedAtIsNull(due.stream().map(ClassSession::getClassId).distinct().toList());
        int sent = 0;
        // mỗi buổi một transaction: một buổi lỗi thì hoàn tác riêng buổi đó (claim cũng hoàn tác nên phút sau thử lại)
        for (ClassSession s : due) {
            try {
                if (Boolean.TRUE.equals(tx.execute(st -> remind(s, now, live)))) {
                    sent++;
                }
            } catch (RuntimeException e) {
                log.warn("Reminder for session {} failed, skipped: {}", s.getId(), e.getMessage());
            }
        }
        return sent;
    }

    private boolean remind(ClassSession s, Instant now, List<ClassStaff> live) {
        if (sessions.claimReminder(s.getId(), now) != 1) {
            return false;
        }
        long at = s.getStartsAt().toEpochMilli();
        notifications.sessionReminder(sessionService.participants(s), s.getId(), at);
        String body = staffBody(s);
        // dedupe theo từng người nhận nên người trùng vai vẫn chỉ một thông báo
        notifications.sessionReminderStaff(recipients(s, live), s.getClassId(), s.getId(), at, body);
        return true;
    }

    /** D-181: người dạy ghi ở buổi nếu còn phân công hiệu lực vào ngày buổi; không thì giáo viên chính đang phụ trách. */
    private static Set<Long> recipients(ClassSession s, List<ClassStaff> live) {
        var day = s.getStartsAt().atZone(ClassService.VN).toLocalDate();
        var active = live.stream().filter(c -> c.getClassId().equals(s.getClassId()) && c.isActiveOn(day)).toList();
        if (active.stream().anyMatch(c -> c.getUserId().equals(s.getTaughtBy()))) {
            return Set.of(s.getTaughtBy());
        }
        return active.stream().filter(c -> "TEACHER".equals(c.getRole())).map(ClassStaff::getUserId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Lớp, giờ, link nếu online; kèm 1-1 ghi tên học viên. */
    private String staffBody(ClassSession s) {
        var sb = new StringBuilder("Lớp ").append(classes.require(s.getClassId()).getName()).append(", ").append(TIME.format(s.getStartsAt()));
        if (s.isTutoring()) {
            reports.displayNames(List.of(s.getStudentId())).stream().findFirst()
                    .ifPresent(r -> sb.append(", kèm 1-1 với ").append(r[1]));
        }
        if (ClassSession.ONLINE.equals(s.getMode()) && s.getMeetingUrl() != null) {
            sb.append(". Link vào lớp: ").append(s.getMeetingUrl());
        }
        return sb.toString();
    }
}
