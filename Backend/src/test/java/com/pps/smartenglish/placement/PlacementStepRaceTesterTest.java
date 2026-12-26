package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.placement.service.PlacementGuestCleanupJob;
import com.pps.smartenglish.support.MutableClockConfig;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-263: các thao tác chạm cùng một lượt chạy đồng thời thì chỉ một bên thắng, không lỗi máy chủ. */
@Import(MutableClockConfig.class)
class PlacementStepRaceTesterTest extends PlacementLiveFixtures {

    private static final int ROUNDS = 6;

    @Autowired PlacementGuestCleanupJob cleanup;

    /** Giáo viên lưu band Nói đúng lúc khách bấm xong hoặc hoãn: hoặc band được lưu, hoặc phần Nói còn thi lại được. */
    @Test
    void speakingBandRacingFinishAndDeferNeverLosesThePart() throws Exception {
        var e = fullBank();
        var link = session(e.bank());
        for (int i = 0; i < ROUNDS; i++) {
            var t = guest(e.bank(), link.token());
            asAdmin(MockMvcRequestBuilders.post(grading(t) + "/speaking/claim"), null).andExpect(status().isOk());
            Callable<Integer> save = () -> code(asAdmin(MockMvcRequestBuilders.put(grading(t) + "/speaking"), Map.of("band", 6)));
            Callable<Integer> finish = () -> code(finishSpeaking(t));
            Callable<Integer> defer = () -> code(defer(t));
            var codes = parallel(List.of(save, finish, defer));

            assertTrue(codes.stream().allMatch(c -> c == 200 || c == 409), codes.toString());
            Integer banded = jdbc.queryForObject("select count(*) from placement_manual_grades where attempt_id = ? and skill = 'SPEAKING'"
                    + " and band is not null", Integer.class, t.id());
            assertEquals(codes.get(0) == 200 ? 1 : 0, banded, codes.toString());
            Boolean done = jdbc.queryForObject("select finished_at is not null from placement_steps where attempt_id = ? and skill = 'SPEAKING'",
                    Boolean.class, t.id());
            assertTrue(done || banded == 0, "có band thì phần Nói phải xong");
            assertEquals("LISTENING", current(t));
        }
    }

    /** Hai tab cùng bắt đầu một phần: một hạn duy nhất; cùng nộp thì tính một lần. */
    @Test
    void twoTabsShareOneClockAndOneSubmit() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("maxUses", 0, "skillOrder", List.of("READING")));
        for (int i = 0; i < ROUNDS; i++) {
            var t = guest(e.bank(), link.token());
            Callable<Integer> start = () -> code(start(t, "READING"));
            assertEquals(List.of(200, 200, 200), parallel(List.of(start, start, start)));
            String deadline = body(start(t, "READING")).get("deadlineAt").asText();
            assertEquals(deadline, body(start(t, "READING")).get("deadlineAt").asText());

            Callable<Integer> submit = () -> code(submit(t, "READING", right(e.reading())));
            var codes = parallel(List.of(submit, submit, submit));
            assertEquals(1, codes.stream().filter(c -> c == 200).count(), codes.toString());
            assertEquals(2, codes.stream().filter(c -> c == 409).count(), codes.toString());
        }
    }

    /** Dọn lượt trống đúng lúc khách lưu nháp: đã báo lưu được thì lượt phải còn. */
    @Test
    void cleanupNeverDeletesAnAttemptWhoseDraftWasAccepted() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("maxUses", 0, "skillOrder", List.of("READING")));
        for (int i = 0; i < ROUNDS; i++) {
            var t = guest(e.bank(), link.token());
            start(t, "READING").andExpect(status().isOk());
            jdbc.update("update placement_attempts set started_at = started_at - interval '10 days' where id = ?", t.id());
            Callable<Integer> save = () -> code(draft(t, "READING", right(e.reading())));
            Callable<Integer> purge = () -> {
                cleanup.tick();
                return 200;
            };
            int saved = parallel(List.of(save, purge)).get(0);
            assertTrue(saved == 200 || saved == 404, "mã " + saved);
            assertEquals(saved == 200 ? 1 : 0, count("select count(*) from placement_attempts where id = " + t.id()));
        }
    }
}
