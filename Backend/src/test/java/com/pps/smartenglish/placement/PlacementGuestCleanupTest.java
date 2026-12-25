package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.placement.service.PlacementGuestCleanupJob;
import com.pps.smartenglish.support.ApiTestBase;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** D-50, D-262: chỉ lượt trống của khách quá 3 ngày bị xóa, kể cả đã nộp. */
class PlacementGuestCleanupTest extends ApiTestBase {

    @Autowired PlacementGuestCleanupJob job;

    private long bank() {
        jdbc.update("insert into question_banks (title, status, mode, purpose, time_limit_sec) values ('Đầu vào', 'DRAFT', 'EXAM', 'PLACEMENT', 600)");
        return jdbc.queryForObject("select max(id) from question_banks", Long.class);
    }

    /** daysAgo ngày trước; userId null = khách; submitted = đã nộp. */
    private long attempt(long bank, Long userId, int daysAgo, boolean submitted) {
        var started = OffsetDateTime.now().minusDays(daysAgo);
        jdbc.update("insert into placement_attempts (bank_id, user_id, guest_token_hash, started_at, time_limit_sec, deadline_at, submitted_at)"
                        + " values (?, ?, ?, ?, 600, ?, ?)", bank, userId, UUID.randomUUID().toString().replace("-", ""),
                started, started.plusSeconds(600), submitted ? started.plusSeconds(300) : null);
        return jdbc.queryForObject("select max(id) from placement_attempts", Long.class);
    }

    private boolean exists(long id) {
        return count("select count(*) from placement_attempts where id = ?", id) == 1;
    }

    private void answers(long id, String column, String json) {
        jdbc.update("update placement_attempts set " + column + " = cast(? as jsonb) where id = ?", json, id);
    }

    @Test
    void deletesOnlyEmptyGuestAttemptsOlderThanTtl() throws Exception {
        long bank = bank();
        var user = register(newEmail(), "Password123!");
        long stale = attempt(bank, null, 4, false);
        long staleSubmitted = attempt(bank, null, 4, true);
        long emptyArrays = attempt(bank, null, 4, true);
        answers(emptyArrays, "draft_answers", "[]");
        answers(emptyArrays, "answers", "[]");
        long fresh = attempt(bank, null, 2, false);
        long drafted = attempt(bank, null, 4, false);
        answers(drafted, "draft_answers", "[{\"questionId\":1}]");
        long answered = attempt(bank, null, 4, true);
        answers(answered, "answers", "[{\"questionId\":1}]");
        long ofUser = attempt(bank, user.id(), 4, true);

        job.tick();

        for (long id : new long[] {stale, staleSubmitted, emptyArrays}) {
            assertEquals(false, exists(id));
        }
        for (long id : new long[] {fresh, drafted, answered, ofUser}) {
            assertEquals(true, exists(id));
        }
        assertEquals(0, job.tick()); // chạy lại không còn gì để xóa
    }
}
