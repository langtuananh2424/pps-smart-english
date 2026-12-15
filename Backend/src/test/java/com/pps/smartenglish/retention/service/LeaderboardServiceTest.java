package com.pps.smartenglish.retention.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.repository.LeaderboardRepository;
import com.pps.smartenglish.retention.repository.LeaderboardRepository.Row;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** HV-GAME-08: hạng khi bằng XP và hạng của tôi khi nằm ngoài nhóm đầu bảng. */
class LeaderboardServiceTest {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final LeaderboardRepository repo = mock(LeaderboardRepository.class);
    private final RetentionProperties props = new RetentionProperties(VN, false, null,
            List.of(new RetentionProperties.Title("Tập sự", 0), new RetentionProperties.Title("Tự tin", 500)),
            null, null, new RetentionProperties.Leaderboard(3));
    // Thứ Tư 16/12/2026 lúc 08:00 giờ VN: tuần là 14..20/12
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-16T01:00:00Z"), VN);
    private final LeaderboardService service = new LeaderboardService(repo, new TitleLadder(props), new Today(clock, props), props);

    @Test
    void tiesShareRankAndMyRankOutsideTopComesFromCountAhead() {
        Instant from = Instant.parse("2026-12-13T17:00:00Z"); // thứ Hai 14/12 00:00 giờ VN
        Instant to = Instant.parse("2026-12-20T17:00:00Z");
        when(repo.top(from, to, null, 3)).thenReturn(List.of(
                new Row(1, "An", false, 90, 600), new Row(2, "Bình", true, 90, 100), new Row(3, "Chi", false, 40, 40)));
        when(repo.periodXp(9, from, to, null)).thenReturn(15L);
        when(repo.countAhead(15, from, to, null)).thenReturn(6L);

        var res = service.weekly(9, "ALL", null);

        assertEquals(LocalDate.of(2026, 12, 14), res.weekStart());
        assertEquals(LocalDate.of(2026, 12, 20), res.weekEnd());
        assertEquals(List.of(1, 1, 3), res.entries().stream().map(e -> e.rank()).toList());
        assertEquals("Tự tin", res.entries().get(0).title());
        assertEquals(LeaderboardService.ANONYMOUS, res.entries().get(1).name());
        assertNull(res.entries().get(1).title());
        assertEquals(7, res.me().rank());
        assertEquals(15, res.me().weekXp());
    }

    @Test
    void myRankInsideTopNeedsNoExtraCount() {
        when(repo.top(any(), any(), isNull(), eq(3))).thenReturn(List.of(new Row(9, "Tôi", true, 50, 50)));
        when(repo.periodXp(eq(9L), any(), any(), isNull())).thenReturn(50L);

        var res = service.weekly(9, null, null);

        assertEquals("Tôi", res.entries().get(0).name()); // ẩn tên nhưng chính mình vẫn thấy tên
        assertEquals(1, res.me().rank());
        verify(repo, never()).countAhead(anyLong(), any(), any(), any());
    }
}
