package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-262 đợt 3: trạng thái quản trị và hàng chờ khớp chặng ở mọi tổ hợp; IDOR; chấm hai kỹ năng cùng lúc; dời giờ ca sau khi mời. */
@Import(MutableClockConfig.class)
class PlacementSpeakingTesterTest extends PlacementLiveFixtures {

    private Writing bank() throws Exception {
        var bank = writingBank();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank.bank() + "/questions"), Map.of("type", "SPEAKING",
                "prompt", "Nói", "payload", Map.of("part", 1, "prompt", "Nói"))).andExpect(status().isCreated());
        return bank;
    }

    private long openSession(int fromSec, int untilSec) throws Exception {
        long id = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 100);
        jdbc.update("update placement_sessions set starts_at = now() + make_interval(secs => ?), entry_until = now() + make_interval(secs => ?) where id = ?",
                fromSec, untilSec, id);
        return id;
    }

    private Taker written(Writing bank) throws Exception {
        var t = guest(bank.bank(), link(bank.bank(), 0).token());
        submitAuto(t, bank);
        write(t, bank, "bài");
        choose(t, openSession(-60, 900)).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("SPEAKING"));
        return t;
    }

    private int staff(String bearer, String method, Taker t, String tail, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), ADMIN + "/grading/" + t.id() + tail);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return code(send(req, bearer));
    }

    private boolean listed(Taker t, String query) throws Exception {
        for (var row : body(asAdmin(get(ADMIN + "/grading?limit=100&" + query), null)).get("data")) {
            if (row.get("attemptId").asLong() == t.id()) {
                return true;
            }
        }
        return false;
    }

    /** Duyệt mọi tổ hợp dữ liệu có thể có của một lượt; so chặng của khách với trạng thái quản trị và hàng chờ Nói. */
    @Test
    void adminStatusAndQueueMatchTheStageInEveryCombination() throws Exception {
        var bank = bank();
        var t = written(bank);
        long far = openSession(3600, 7200);
        long open = openSession(-60, 900);
        long over = openSession(-7200, -3600);
        long farCancelled = openSession(3600, 7200);
        long openCancelled = openSession(-60, 900);
        jdbc.update("update placement_sessions set status = 'CANCELLED' where id in (?, ?)", farCancelled, openCancelled);
        var sessions = new ArrayList<Long>(List.of(far, open, over, farCancelled, openCancelled));
        sessions.add(null);
        var mismatches = new ArrayList<String>();
        int combos = 0;
        boolean[] tf = {false, true};
        // 0: chưa nộp tự chấm, 1: chưa viết, 2: đang viết, 3: đã nộp Viết
        for (int phase = 0; phase <= 3; phase++) {
            for (Long session : sessions) {
                for (boolean speaking : tf) {
                    for (int bits = 0; bits < (phase < 3 ? 1 : 64); bits++) {
                        boolean invited = (bits & 1) != 0;
                        boolean absent = (bits & 2) != 0;
                        boolean retake = (bits & 4) != 0;
                        boolean writingBand = (bits & 8) != 0;
                        boolean speakingBand = (bits & 16) != 0;
                        boolean requested = (bits & 32) != 0;
                        if (!speaking && (invited || absent || retake || speakingBand || requested) || absent && speakingBand) {
                            continue; // máy chủ không bao giờ ghi ra
                        }
                        boolean done = phase == 3 && writingBand && (speakingBand || !speaking);
                        jdbc.update("update placement_attempts set submitted_at = case when ? then now() end, session_id = ?, has_speaking = ?,"
                                        + " writing_started_at = case when ? then now() end, writing_deadline_at = case when ? then now() + interval '1 hour' end,"
                                        + " writing_submitted_at = case when ? then now() end, speaking_invited_at = case when ? then now() end,"
                                        + " speaking_absent_at = case when ? then now() end, speaking_requested_at = case when ? then now() end, speaking_retake = ?, overall_band = ? where id = ?",
                                phase >= 1, session, speaking, phase >= 2, phase >= 2, phase == 3, invited, absent, requested, retake,
                                done ? new BigDecimal("5.0") : null, t.id());
                        jdbc.update("update placement_manual_grades set band = case when skill = 'WRITING' then ?::numeric else ?::numeric end where attempt_id = ?",
                                writingBand ? new BigDecimal("5.0") : null, speakingBand ? new BigDecimal("5.0") : null, t.id());
                        combos++;
                        var live = state(t).get("live");
                        String stage = live.get("stage").asText();
                        String issue = live.get("sessionIssue").asText();
                        String expected = switch (stage) {
                            case "AUTO" -> "IN_PROGRESS";
                            case "CHOOSE_SESSION" -> "ABSENT".equals(issue) ? "ABSENT" : "NEED_SESSION";
                            case "WAITING" -> "BOOKED";
                            case "READY" -> "NEED_WRITING";
                            default -> stage;
                        };
                        String actual = body(asAdmin(get(ADMIN + "/results/" + t.id()), null)).get("status").asText();
                        String at = "phase=" + phase + " ca=" + sessions.indexOf(session) + " nói=" + speaking + " bits=" + bits + " chặng=" + stage + "/" + issue;
                        if (!expected.equals(actual)) {
                            mismatches.add(at + " quản trị=" + actual);
                        }
                        if (phase == 3 && speaking) {
                            boolean queued = listed(t, "skill=SPEAKING");
                            if (queued != ("SPEAKING".equals(stage) || speakingBand)) {
                                mismatches.add(at + " hàng chờ=" + queued);
                            }
                            if (listed(t, "status=ABSENT") != "ABSENT".equals(issue)) {
                                mismatches.add(at + " lọc vắng sai");
                            }
                        }
                        if (phase == 3 && listed(t, "status=REQUESTED") != (requested && !invited && !absent && !speakingBand)) {
                            mismatches.add(at + " lọc xin thi sai");
                        }
                        if (phase == 3 && !listed(t, "skill=WRITING")) {
                            mismatches.add(at + " mất dòng Viết");
                        }
                    }
                }
            }
        }
        assertTrue(combos > 150, "combos " + combos);
        assertEquals(List.of(), mismatches);
    }

    @Test
    void speakingPaperBelongsToItsTaker() throws Exception {
        var bank = bank();
        var mine = written(bank);
        var other = written(bank);
        String learner = register(newEmail(), "Passw0rd!").accessToken();
        as(mine, get(url(mine, "/speaking")), null).andExpect(status().isOk());
        for (var stranger : List.of(new Taker(mine.id(), other.token(), null), new Taker(mine.id(), null, null), new Taker(mine.id(), null, learner))) {
            as(stranger, get(url(mine, "/speaking")), null).andExpect(status().isForbidden());
        }
    }

    /** Hai giáo viên lưu Viết và Nói cùng lúc: band tổng cuối luôn tính từ cả hai điểm mới nhất. */
    @Test
    void gradingBothSkillsAtOnceKeepsTheOverallBandRight() throws Exception {
        var bank = bank();
        String a = withRole("TEACHER").accessToken();
        String b = withRole("TEACHER").accessToken();
        for (int round = 0; round < 6; round++) {
            var t = written(bank);
            assertEquals(200, staff(a, "POST", t, "/speaking/claim", null));
            assertEquals(200, staff(b, "POST", t, "/claim", null));
            BigDecimal speaking = new BigDecimal(4 + round % 3);
            BigDecimal writing = new BigDecimal(8 - round % 4);
            var codes = parallel(List.of(() -> staff(a, "PUT", t, "/speaking", Map.of("band", speaking)),
                    () -> staff(b, "PUT", t, "/writing", Map.of("band", writing))));
            assertEquals(List.of(200, 200), codes);
            double auto = state(t).at("/result/skills/READING/band").asDouble();
            double expected = Math.floor((auto + speaking.doubleValue() + writing.doubleValue()) / 3 * 2 + 0.5) / 2;
            assertEquals(expected, state(t).at("/result/overallBand").asDouble());
        }
    }

    /** 16.1: đã được mời thì không đổi ca. Quản trị dời giờ mở của ca thi lại trong lúc đang thi không được làm gián đoạn. */
    @Test
    void reschedulingARetakeSessionDoesNotInterruptAnInvitedExam() throws Exception {
        var bank = bank();
        var t = written(bank);
        String teacher = withRole("TEACHER").accessToken();
        staff(teacher, "POST", t, "/speaking/claim", null);
        assertEquals(200, staff(teacher, "POST", t, "/speaking/absent", null));
        long retake = openSession(-30, 900);
        choose(t, retake).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("SPEAKING"));
        assertEquals(200, staff(teacher, "POST", t, "/speaking/claim", null));
        assertEquals(200, staff(teacher, "POST", t, "/speaking/invite", Map.of("roomUrl", "https://zoom.us/j/1")));
        asAdmin(put(ADMIN + "/sessions/" + retake), Map.of("startsAt", Instant.now().plusSeconds(1800).toString(),
                "entryUntil", Instant.now().plusSeconds(3600).toString(), "capacity", 10)).andExpect(status().isOk());
        assertEquals("SPEAKING", stage(t));
        choose(t, openSession(-30, 900)).andExpect(status().isConflict());
        assertEquals(200, staff(teacher, "PUT", t, "/speaking", Map.of("band", 6)));
    }
}
