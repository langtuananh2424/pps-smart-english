package com.pps.smartenglish.classroom.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Mỗi phút nhắc các buổi học sắp bắt đầu (FR-SES-03). */
@Component
@ConditionalOnProperty(prefix = "app.classroom", name = "reminder-jobs-enabled", havingValue = "true", matchIfMissing = true)
public class SessionReminderJob {

    private static final Logger log = LoggerFactory.getLogger(SessionReminderJob.class);

    private final SessionReminderService reminders;
    private final AssignmentReminderService assignmentReminders;

    SessionReminderJob(SessionReminderService reminders, AssignmentReminderService assignmentReminders) {
        this.reminders = reminders;
        this.assignmentReminders = assignmentReminders;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public void run() {
        try {
            int n = reminders.sendDue();
            if (n > 0) {
                log.info("Sent reminders for {} upcoming sessions", n);
            }
            int m = assignmentReminders.sendDue();
            if (m > 0) {
                log.info("Sent due-date reminders for {} assignments", m);
            }
        } catch (RuntimeException e) {
            log.warn("Session reminder job failed: {}", e.getMessage());
        }
    }
}
