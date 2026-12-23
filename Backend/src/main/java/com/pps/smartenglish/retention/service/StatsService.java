package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.api.StatsReader;
import com.pps.smartenglish.profile.domain.UserProfile;
import com.pps.smartenglish.profile.dto.StatsResponse;
import com.pps.smartenglish.profile.repository.UserProfileRepository;
import com.pps.smartenglish.retention.repository.ActivityDayRepository;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** GET /api/me/stats: XP, danh hiệu, streak. Streak hiển thị 0 khi đã đứt, không cần job đặt lại. */
@Service
public class StatsService implements StatsReader {

    private final UserProfileRepository profiles;
    private final ActivityDayRepository activity;
    private final Today today;
    private final TitleLadder titles;

    StatsService(UserProfileRepository profiles, ActivityDayRepository activity, Today today, TitleLadder titles) {
        this.profiles = profiles;
        this.activity = activity;
        this.today = today;
        this.titles = titles;
    }

    @Transactional(readOnly = true)
    @Override
    public StatsResponse stats(long userId) {
        UserProfile p = profiles.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "not_found", "Không tìm thấy hồ sơ"));
        LocalDate d = today.date();
        LocalDate last = p.getLastActiveDate();
        LocalDate monday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        boolean activeToday = d.equals(last);
        int streak = activeToday || d.minusDays(1).equals(last) ? p.getStreakCurrent() : 0;

        TitleLadder.Rung rung = titles.at(p.getXp());
        var next = rung.next();
        return new StatsResponse(p.getXp(), streak, p.getStreakBest(), last, rung.current().name(),
                next == null ? null : next.name(), next == null ? null : next.minXp(), activeToday,
                activity.findDays(userId, monday, monday.plusDays(6)), rung.current().minXp());
    }
}
