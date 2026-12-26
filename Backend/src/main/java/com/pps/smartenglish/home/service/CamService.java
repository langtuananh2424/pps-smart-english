package com.pps.smartenglish.home.service;

import com.pps.smartenglish.commerce.api.EnrolledCourse;
import com.pps.smartenglish.commerce.api.EnrollmentReader;
import com.pps.smartenglish.exercise.api.AttemptReader;
import com.pps.smartenglish.home.config.CamProperties;
import com.pps.smartenglish.home.dto.HomeDtos.CamMessage;
import com.pps.smartenglish.home.dto.HomeDtos.CamMessages;
import com.pps.smartenglish.home.service.cam.CamContext;
import com.pps.smartenglish.home.service.cam.CamContext.ExpiringCourse;
import com.pps.smartenglish.home.service.cam.CamContext.OpenAttempt;
import com.pps.smartenglish.home.service.cam.CamRule;
import com.pps.smartenglish.profile.api.ProfileReader;
import com.pps.smartenglish.retention.api.StatsReader;
import com.pps.smartenglish.retention.api.UnreadCounter;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /api/me/cam-messages (D-53): lời nhắn theo quy tắc, không gọi AI, không trừ lượt. Lời chào luôn đứng đầu;
 * phần còn lại theo thứ tự ưu tiên của các CamRule. Tối đa MAX tin gồm cả lời chào.
 */
@Service
public class CamService {

    static final int MAX = 3;

    private final List<CamRule> rules;
    private final ProfileReader profiles;
    private final StatsReader stats;
    private final UnreadCounter notifications;
    private final EnrollmentReader enrollments;
    private final AttemptReader attempts;
    private final CamProperties props;
    private final VnDay day;

    CamService(List<CamRule> rules, ProfileReader profiles, StatsReader stats, UnreadCounter notifications,
               EnrollmentReader enrollments, AttemptReader attempts, CamProperties props, VnDay day) {
        this.rules = rules;
        this.profiles = profiles;
        this.stats = stats;
        this.notifications = notifications;
        this.enrollments = enrollments;
        this.attempts = attempts;
        this.props = props;
        this.day = day;
    }

    @Transactional(readOnly = true)
    public CamMessages messages(long userId) {
        var now = day.now();
        var ctx = new CamContext(userId,
                profiles.displayName(userId).orElse("bạn"), now, stats.stats(userId),
                notifications.unreadCount(userId), expiring(userId, now.toInstant()), openAttempt(userId, now.toInstant()));
        List<CamMessage> out = rules.stream().map(r -> r.evaluate(ctx)).flatMap(Optional::stream).limit(MAX).toList();
        return new CamMessages(out);
    }

    private Optional<ExpiringCourse> expiring(long userId, Instant now) {
        List<EnrolledCourse> rows = enrollments.expiring(userId, now, now.plus(Duration.ofDays(props.expiringDays())));
        return rows.stream().findFirst().map(c -> {
            long days = Math.max(1, (Duration.between(now, c.expiresAt()).toSeconds() + 86_399) / 86_400); // làm tròn lên
            return new ExpiringCourse(c.slug(), c.title(), days);
        });
    }

    private Optional<OpenAttempt> openAttempt(long userId, Instant now) {
        return attempts.openAttempt(userId, now)
                // D-152: lượt Luyện thêm mở ở màn riêng, không phải /bai-tap/{bộ neo}
                .map(a -> new OpenAttempt(a.extra() ? "/bai-tap/luyen-them/" + a.attemptId() : "/bai-tap/" + a.bankId(),
                        a.extra() ? "Luyện thêm" : a.bankTitle(), a.remainingSec()));
    }
}
