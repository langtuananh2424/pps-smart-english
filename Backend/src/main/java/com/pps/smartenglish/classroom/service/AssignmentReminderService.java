package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.Assignment;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.classroom.repository.ClassSettingsRepository;
import com.pps.smartenglish.retention.service.NotificationService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-ASG-02, D-124: nhắc những người nhận chưa nộp trước hạn theo số giờ admin cài. Mỗi bài được nhận bằng một UPDATE có điều kiện
 * (claimReminder) nên nhiều instance chạy job vẫn nhắc đúng một lần.
 */
@Service
public class AssignmentReminderService {

    private final ClassSettingsRepository settings;
    private final AssignmentRepository assignments;
    private final ClassService classes;
    private final AiAssignmentSubmissions aiSubmissions;
    private final NotificationService notifications;

    private final TransactionTemplate tx;

    private static final Logger log = LoggerFactory.getLogger(AssignmentReminderService.class);

    AssignmentReminderService(ClassSettingsRepository settings, AssignmentRepository assignments, ClassService classes,
                              AiAssignmentSubmissions aiSubmissions, NotificationService notifications, TransactionTemplate tx) {
        this.tx = tx;
        this.settings = settings;
        this.assignments = assignments;
        this.classes = classes;
        this.aiSubmissions = aiSubmissions;
        this.notifications = notifications;
    }

    /** Trả số bài đã nhắc. */
    public int sendDue() {
        Instant now = classes.now();
        Instant until = now.plus(Duration.ofHours(settings.findById(1).orElseThrow().getAssignmentReminderHours()));
        int sent = 0;
        // mỗi bài một transaction: bài lỗi hoàn tác riêng bài đó (claim cũng hoàn tác nên lần sau thử lại)
        for (Assignment a : assignments.dueForReminder(now, until)) {
            try {
                if (Boolean.TRUE.equals(tx.execute(st -> remind(a, now)))) {
                    sent++;
                }
            } catch (RuntimeException e) {
                log.warn("Reminder for assignment {} failed, skipped: {}", a.getId(), e.getMessage());
            }
        }
        return sent;
    }

    private boolean remind(Assignment a, Instant now) {
        if (assignments.claimReminder(a.getId(), now) != 1) {
            return false;
        }
        // r[2] null = chưa có lượt đã nộp; bài Viết/Nói thì người đã nộp lấy từ phiên viết, lượt nói
        Set<Long> submitted = a.isAiQuestion() ? aiSubmissions.latestByUser(a).keySet() : Set.of();
        var recipients = assignments.progress(List.of(a.getId())).stream()
                .filter(r -> r[2] == null && !submitted.contains(((Number) r[0]).longValue()))
                .map(r -> ((Number) r[0]).longValue())
                .toList();
        notifications.assignmentDue(recipients, a.getClassId(), a.getId());
        return true;
    }
}
