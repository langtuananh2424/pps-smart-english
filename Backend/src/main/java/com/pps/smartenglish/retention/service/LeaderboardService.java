package com.pps.smartenglish.retention.service;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.dto.LeaderboardDtos.ClassOption;
import com.pps.smartenglish.retention.dto.LeaderboardDtos.Entry;
import com.pps.smartenglish.retention.dto.LeaderboardDtos.LeaderboardResponse;
import com.pps.smartenglish.retention.dto.LeaderboardDtos.Me;
import com.pps.smartenglish.retention.repository.LeaderboardRepository;
import com.pps.smartenglish.retention.repository.LeaderboardRepository.Row;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * HV-GAME-08: bảng xếp hạng theo XP trong tuần (thứ Hai 00:00 đến hết Chủ nhật, giờ Việt Nam), toàn hệ thống hoặc trong một
 * lớp học viên đang học. Chỉ người có XP trong tuần mới lên bảng. Người chọn ẩn tên vẫn được xếp hạng nhưng người khác chỉ
 * thấy nhãn ẩn danh.
 */
@Service
public class LeaderboardService {

    public static final String ANONYMOUS = "Học viên ẩn danh";
    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_CLASS = "CLASS";

    private final LeaderboardRepository repo;
    private final TitleLadder titles;
    private final Today today;
    private final RetentionProperties props;

    LeaderboardService(LeaderboardRepository repo, TitleLadder titles, Today today, RetentionProperties props) {
        this.repo = repo;
        this.titles = titles;
        this.today = today;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse weekly(long userId, String scope, Long classId) {
        List<ClassOption> classes = repo.activeClasses(userId);
        Long scopeClass = resolveClass(scope, classId, classes);
        LocalDate monday = today.date().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Instant from = monday.atStartOfDay(props.zone()).toInstant();
        Instant to = monday.plusDays(7).atStartOfDay(props.zone()).toInstant();

        List<Row> rows = repo.top(from, to, scopeClass, Math.max(1, props.leaderboard().size()));
        List<Entry> entries = new ArrayList<>(rows.size());
        Integer myRank = null;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            // cùng XP cùng hạng (1, 2, 2, 4): hạng = vị trí của người đầu tiên có số XP này
            int rank = i > 0 && rows.get(i - 1).periodXp() == r.periodXp() ? entries.get(i - 1).rank() : i + 1;
            boolean me = r.userId() == userId;
            boolean masked = r.hidden() && !me;
            entries.add(new Entry(rank, masked ? ANONYMOUS : r.displayName(),
                    masked ? null : titles.at(r.totalXp()).current().name(), r.periodXp(), me));
            if (me) {
                myRank = rank;
            }
        }
        long myXp = repo.periodXp(userId, from, to, scopeClass);
        if (myRank == null && myXp > 0) {
            myRank = (int) Math.min(Integer.MAX_VALUE, repo.countAhead(myXp, from, to, scopeClass) + 1);
        }
        return new LeaderboardResponse(scopeClass == null ? SCOPE_ALL : SCOPE_CLASS, scopeClass, monday, monday.plusDays(6),
                entries, new Me(myRank, myXp, repo.hidden(userId)), classes);
    }

    @Transactional
    public void setHidden(long userId, boolean hidden) {
        repo.setHidden(userId, hidden);
    }

    /** Lớp phải là lớp học viên đang học; lớp khác trả 404 như không tồn tại, không lộ lớp của người khác. */
    private static Long resolveClass(String scope, Long classId, List<ClassOption> classes) {
        if (scope == null || SCOPE_ALL.equals(scope)) {
            return null;
        }
        if (!SCOPE_CLASS.equals(scope) || classId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "invalid_scope", "Phạm vi bảng xếp hạng không hợp lệ");
        }
        if (classes.stream().noneMatch(c -> c.id() == classId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "class_not_found", "Không tìm thấy lớp");
        }
        return classId;
    }
}
