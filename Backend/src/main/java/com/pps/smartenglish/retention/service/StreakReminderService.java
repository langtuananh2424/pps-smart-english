package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.profile.domain.UserProfile;
import com.pps.smartenglish.profile.repository.UserProfileRepository;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Nhắc giữ chuỗi (Q-20): người có chuỗi, hôm qua có học, hôm nay chưa. Dedupe STREAK:{ngày} bằng chèn-nếu-chưa-có nên
 * chạy nhiều vòng trong khung 20:00 hay nhiều instance cùng chạy cũng chỉ gửi một lần cho mỗi người.
 */
@Service
public class StreakReminderService {

    static final int BATCH = 500;
    static final Duration PUSH_TTL = Duration.ofHours(4);

    private final UserProfileRepository profiles;
    private final NotificationService notifications;
    private final Today today;

    StreakReminderService(UserProfileRepository profiles, NotificationService notifications, Today today) {
        this.profiles = profiles;
        this.notifications = notifications;
        this.today = today;
    }

    /** Trả số thông báo vừa tạo. Lỗi từng người được bắt và log, không dừng cả lô. */
    public int remindAll() {
        LocalDate d = today.date();
        int created = 0;
        long after = 0;
        List<UserProfile> batch;
        do {
            batch = profiles.findStreakReminderBatch(d.minusDays(1), after, PageRequest.of(0, BATCH));
            if (!batch.isEmpty()) {
                after = batch.getLast().getUserId();
                created += notifications.streakReminders(batch, d, PUSH_TTL);
            }
        } while (batch.size() == BATCH);
        return created;
    }
}
