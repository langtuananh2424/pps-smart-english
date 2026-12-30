package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.pps.smartenglish.support.MutableClockConfig;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/** D-263: chặng của khách, trạng thái quản trị (SQL) và hàng chờ chấm khớp nhau ở mọi tổ hợp dữ liệu phần và điểm. */
@Import(MutableClockConfig.class)
class PlacementStageMatchTest extends PlacementLiveFixtures {

    private static final String[] SKILLS = {"SPEAKING", "READING", "WRITING"};

    private boolean listed(Taker t, String skill) throws Exception {
        for (var row : body(asAdmin(get(ADMIN + "/grading?limit=100"), null)).get("data")) {
            if (row.get("attemptId").asLong() == t.id() && row.get("skill").asText().equals(skill)) {
                return true;
            }
        }
        return false;
    }

    /** Band chỉ có khi phần đã xong (lưu band Nói làm phần Nói tự xong; Viết chấm sau khi nộp). */
    private static boolean possible(int finished, int banded) {
        return ((banded & 1) == 0 || (finished & 1) != 0) && ((banded & 2) == 0 || (finished & 4) != 0);
    }

    @Test
    void adminStatusAndQueueMatchTheStageInEveryCombination() throws Exception {
        jdbc.update("delete from placement_attempts");
        var e = speakingBank();
        var t = guest(e);
        for (String skill : new String[] {"SPEAKING", "WRITING"}) {
            jdbc.update("insert into placement_manual_grades (attempt_id, skill) values (?, ?) on conflict do nothing", t.id(), skill);
        }
        var mismatches = new ArrayList<String>();
        int[][] orders = {{1, 2, 3}, {3, 1, 2}};
        int combos = 0;
        for (var order : orders) {
            for (int finished = 0; finished < 8; finished++) {
                for (int banded = 0; banded < 4; banded++) {
                    for (boolean started : new boolean[] {false, true}) {
                        if (possible(finished, banded)) {
                            check(t, order, finished, banded, started, mismatches);
                            combos++;
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), mismatches);
        assertEquals(2 * 2 * 18, combos);
    }

    private void check(Taker t, int[] order, int finished, int banded, boolean started, List<String> mismatches) throws Exception {
        boolean speakingBand = (banded & 1) != 0;
        boolean writingBand = (banded & 2) != 0;
        boolean[] done = {(finished & 1) != 0, (finished & 2) != 0, (finished & 4) != 0};
        for (int i = 0; i < 3; i++) {
            jdbc.update("update placement_steps set position = ?, finished_at = " + (done[i] ? "now()" : "null")
                    + ", started_at = " + (started || done[i] ? "now()" : "null") + ", deadline_at = "
                    + ((started || done[i]) && !SKILLS[i].equals("SPEAKING") ? "now() + interval '1 hour'" : "null")
                    + " where attempt_id = ? and skill = ?",
                    order[i], t.id(), SKILLS[i]);
        }
        jdbc.update("update placement_manual_grades set " + (speakingBand ? "band = 6, graded_at = now()" : "band = null, graded_at = null")
                + " where attempt_id = ? and skill = 'SPEAKING'", t.id());
        jdbc.update("update placement_manual_grades set " + (writingBand ? "band = 6, graded_at = now()" : "band = null, graded_at = null")
                + " where attempt_id = ? and skill = 'WRITING'", t.id());
        jdbc.update("update placement_attempts set submitted_at = " + (finished == 7 ? "now()" : "null") + " where id = ?", t.id());

        // phần đang tới lượt theo thứ tự
        String first = "";
        int best = 9;
        for (int i = 0; i < 3; i++) {
            if (!done[i] && order[i] < best) {
                best = order[i];
                first = SKILLS[i];
            }
        }
        String stage = stage(t);
        String admin = body(asAdmin(get(ADMIN + "/results/" + t.id()), null)).get("status").asText();
        String expected = switch (stage) {
            case "GRADING", "DONE" -> stage;
            default -> "IN_PROGRESS";
        };
        String where = "order=" + order[0] + order[1] + order[2] + " finished=" + finished + " banded=" + banded + " started=" + started;
        if (!admin.equals(expected) || !current(t).equals(first)) {
            mismatches.add(where + " stage=" + stage + " admin=" + admin);
        }
        if (listed(t, "SPEAKING") != (speakingBand || done[0] || first.equals("SPEAKING"))) {
            mismatches.add(where + " speaking queue");
        }
        if (listed(t, "WRITING") != (writingBand || done[2])) {
            mismatches.add(where + " writing queue");
        }
    }
}
