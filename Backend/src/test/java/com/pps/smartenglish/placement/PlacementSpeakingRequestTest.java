package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-TEST-01, FR-ADM-06, D-263: Viết làm ngay, Nói xin thi ngay hoặc hẹn ca (đặc tả 17, 17.7). */
@Import(MutableClockConfig.class)
class PlacementSpeakingRequestTest extends PlacementLiveFixtures {

    private static final String ROOM = "https://zoom.us/j/duyet";

    private ResultActions request(Taker t) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/speaking/request")), null);
    }

    private ResultActions withdraw(Taker t) throws Exception {
        return as(t, delete(url(t, "/speaking/request")), null);
    }

    private ResultActions staff(Account who, Taker t, String tail, Object body) throws Exception {
        var req = MockMvcRequestBuilders.post(ADMIN + "/grading/" + t.id() + "/speaking/" + tail);
        if (body != null) {
            req.contentType("application/json").content(json.writeValueAsString(body));
        }
        return send(req, who.accessToken());
    }

    private Taker waiting(Writing bank, long session) throws Exception {
        var t = submittedWriting(bank);
        choose(t, session).andExpect(status().isOk());
        return t;
    }

    private String adminStatus(Taker t) throws Exception {
        return body(asAdmin(get(ADMIN + "/results/" + t.id()), null)).get("status").asText();
    }

    private void expect(Taker t, String stage, String issue, String adminStatus) throws Exception {
        var live = state(t).get("live");
        assertEquals(stage, live.get("stage").asText());
        assertEquals(issue == null ? "null" : issue, live.get("sessionIssue").asText());
        assertEquals(adminStatus, adminStatus(t));
    }

    private boolean listed(Taker t, String query) throws Exception {
        for (var row : body(asAdmin(get(ADMIN + "/grading?limit=100&" + query), null)).get("data")) {
            if (row.get("attemptId").asLong() == t.id() && "SPEAKING".equals(row.get("skill").asText())) {
                return true;
            }
        }
        return false;
    }

    private boolean holdsSeat(Taker t) {
        return count("select count(*) from placement_attempts where id = ? and session_id is not null", t.id()) == 1;
    }

    private long holders(Taker t) {
        return count("select count(*) from placement_manual_grades where attempt_id = ? and skill = 'SPEAKING' and grader_id is not null",
                t.id());
    }

    @Test
    void writingStartsWithoutSessionAndSpeakingStagesFollow() throws Exception {
        var bank = speakingBank();
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        expect(t, "AUTO", null, "IN_PROGRESS");
        request(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_locked"));
        submitAuto(t, bank);
        expect(t, "READY", null, "NEED_WRITING");
        asAdmin(get(ADMIN + "/results?status=NEED_WRITING&limit=100"), null)
                .andExpect(jsonPath("$.data[?(@.id==" + t.id() + ")]").isNotEmpty());
        request(t).andExpect(status().isConflict());
        choose(t, soonSession(3)).andExpect(status().isConflict());
        startWriting(t).andExpect(status().isOk());
        expect(t, "WRITING", null, "WRITING");
        request(t).andExpect(status().isConflict());
        as(t, get(url(t, "/speaking")), null).andExpect(status().isConflict());
        as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, "bài")).andExpect(status().isOk())
                .andExpect(jsonPath("$.live.speaking.requested").value(false));
        expect(t, "CHOOSE_SESSION", null, "NEED_SESSION");
        as(t, get(url(t, "/speaking")), null).andExpect(status().isOk());
        assertFalse(listed(t, "skill=SPEAKING"));

        long later = session(Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), 3);
        choose(t, later).andExpect(status().isOk());
        expect(t, "WAITING", null, "BOOKED");
        assertFalse(listed(t, "skill=SPEAKING"));
        request(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("SPEAKING"))
                .andExpect(jsonPath("$.live.speaking.requested").value(true)).andExpect(jsonPath("$.live.session.id").value(later));
        var at = jdbc.queryForObject("select speaking_requested_at from placement_attempts where id = ?", java.sql.Timestamp.class, t.id());
        request(t).andExpect(status().isOk());
        assertEquals(at, jdbc.queryForObject("select speaking_requested_at from placement_attempts where id = ?",
                java.sql.Timestamp.class, t.id()));
        expect(t, "SPEAKING", null, "SPEAKING");
        assertTrue(listed(t, "status=REQUESTED"));
        assertTrue(listed(t, "status=WAITING"));
        withdraw(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("WAITING"));
        withdraw(t).andExpect(status().isOk());
        assertFalse(listed(t, "status=REQUESTED"));

        // hẹn lại: vẫn giữ ca; chọn lại đúng ca chỉ xóa dấu hẹn lại
        var teacher = withRole("TEACHER");
        staff(teacher, t, "decline", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_speaking_closed"));
        request(t).andExpect(status().isOk());
        asAdmin(get(ADMIN + "/grading/" + t.id()), null).andExpect(jsonPath("$.speaking.requestedAt").isNotEmpty())
                .andExpect(jsonPath("$.sessionId").value(later)).andExpect(jsonPath("$.speaking.available").value(true));
        staff(teacher, t, "decline", null).andExpect(status().isOk()).andExpect(jsonPath("$.speaking.holder").value(nullValue()))
                .andExpect(jsonPath("$.speaking.requestedAt").value(nullValue()));
        expect(t, "WAITING", "DECLINED", "BOOKED");
        assertEquals(1, count("select count(*) from audit_logs where action = 'PLACEMENT_SPEAKING_DECLINE' and target_id = ?",
                String.valueOf(t.id())));
        choose(t, later).andExpect(status().isOk());
        expect(t, "WAITING", null, "BOOKED");

        // không có ca mà bị hẹn lại
        jdbc.update("update placement_attempts set session_id = null where id = ?", t.id());
        request(t).andExpect(status().isOk());
        staff(teacher, t, "decline", null).andExpect(status().isOk());
        expect(t, "CHOOSE_SESSION", "DECLINED", "NEED_SESSION");
        request(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.sessionIssue").value(nullValue()));

        // duyệt: tự nhận bài, mời, không cần giữ trước; đã mời thì khách không đổi được nữa
        staff(teacher, t, "invite", Map.of("roomUrl", ROOM)).andExpect(status().isOk())
                .andExpect(jsonPath("$.speaking.mine").value(true)).andExpect(jsonPath("$.speaking.requestedAt").value(nullValue()));
        assertEquals(ROOM, state(t).at("/live/speaking/roomUrl").asText());
        assertFalse(state(t).at("/live/speaking/requested").asBoolean());
        withdraw(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_locked"));
        request(t).andExpect(status().isConflict());
        choose(t, later).andExpect(status().isConflict());
        staff(teacher, t, "decline", null).andExpect(status().isConflict());
        assertFalse(listed(t, "status=REQUESTED"));
        assertEquals(0, count("select count(*) from audit_logs where target_type = 'PLACEMENT_ATTEMPT' and target_id = ?"
                + " and concat(before_value::text, after_value::text) ~ 'zoom|0912345678'", String.valueOf(t.id())));
    }

    @Test
    void approvalReleasesTheFutureSeatAndRemovalFollowsInvitation() throws Exception {
        var bank = speakingBank();
        long only = session(Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), 1);
        var t = waiting(bank, only);
        var other = submittedWriting(bank);
        choose(other, only).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_full"));
        request(t).andExpect(status().isOk());
        var teacher = withRole("TEACHER");
        staff(teacher, t, "invite", null).andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value(nullValue()));
        assertFalse(holdsSeat(t));
        expect(t, "SPEAKING", null, "SPEAKING");
        choose(other, only).andExpect(status().isOk());
        asAdmin(delete(ADMIN + "/sessions/" + only + "/attempts/" + other.id()), null).andExpect(status().isNoContent());

        // ca đã tới giờ thì giữ chỗ khi mời, và đã mời thì không gỡ được
        long started = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 5);
        choose(other, started).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("SPEAKING"));
        staff(teacher, other, "claim", null).andExpect(status().isOk());
        staff(teacher, other, "invite", null).andExpect(status().isOk());
        assertTrue(holdsSeat(other));
        asAdmin(delete(ADMIN + "/sessions/" + started + "/attempts/" + other.id()), null).andExpect(status().isConflict());
    }

    @Test
    void absentThenRequestAgainAndUndoAbsenceReturnsToQueue() throws Exception {
        var bank = speakingBank();
        var t = submittedWriting(bank);
        var teacher = withRole("TEACHER");
        request(t).andExpect(status().isOk());
        staff(teacher, t, "invite", Map.of("roomUrl", ROOM)).andExpect(status().isOk());
        staff(teacher, t, "absent", null).andExpect(status().isOk());
        expect(t, "CHOOSE_SESSION", "ABSENT", "ABSENT");
        assertFalse(state(t).at("/live/speaking/requested").asBoolean());
        assertFalse(listed(t, "status=REQUESTED"));
        // gỡ dấu vắng: yêu cầu còn nên trở lại hàng chờ, chưa còn lời mời
        staff(teacher, t, "claim", null).andExpect(status().isOk());
        expect(t, "SPEAKING", null, "SPEAKING");
        assertTrue(state(t).at("/live/speaking/requested").asBoolean());
        assertFalse(state(t).at("/live/speaking/invited").asBoolean());
        assertTrue(listed(t, "status=REQUESTED"));

        staff(teacher, t, "absent", null).andExpect(status().isOk());
        request(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.stage").value("SPEAKING"))
                .andExpect(jsonPath("$.live.retake").value(true)).andExpect(jsonPath("$.live.speaking.requested").value(true))
                .andExpect(jsonPath("$.live.speaking.invited").value(false)).andExpect(jsonPath("$.live.speaking.roomUrl").value(nullValue()));
        assertTrue(listed(t, "status=REQUESTED"));

        // vắng ở ca đã tới giờ rồi xin lại: không giữ ca cũ
        long started = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 5);
        choose(t, started).andExpect(status().isOk());
        staff(teacher, t, "claim", null).andExpect(status().isOk());
        staff(teacher, t, "absent", null).andExpect(status().isOk());
        request(t).andExpect(status().isOk()).andExpect(jsonPath("$.live.session").value(nullValue()));
        staff(teacher, t, "decline", null).andExpect(status().isOk());
        expect(t, "CHOOSE_SESSION", "DECLINED", "NEED_SESSION");
    }

    @Test
    void concurrentApprovalsDeclinesAndLearnerActionsAreSerialized() throws Exception {
        var bank = speakingBank();
        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        long far = session(Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), 100);
        for (int round = 0; round < 3; round++) {
            var t = submittedWriting(bank);
            request(t).andExpect(status().isOk());
            var codes = parallel(List.of(() -> code(staff(first, t, "invite", null)), () -> code(staff(second, t, "invite", null))));
            assertEquals(List.of(200, 409), codes.stream().sorted().toList());
            assertEquals(1, holders(t));

            var d = submittedWriting(bank);
            request(d).andExpect(status().isOk());
            var mixed = parallel(List.of(() -> code(staff(first, d, "invite", null)), () -> code(staff(second, d, "decline", null))));
            assertEquals(List.of(200, 409), mixed.stream().sorted().toList());
            assertEquals(1, count("select count(*) from placement_attempts where id = ?"
                    + " and (speaking_invited_at is null) <> (speaking_declined_at is null)", d.id()));
            assertEquals(mixed.get(0) == 200 ? 1 : 0, holders(d));

            var w = waiting(bank, far);
            request(w).andExpect(status().isOk());
            var withdrawn = parallel(List.of(() -> code(staff(first, w, "invite", null)), () -> code(withdraw(w))));
            assertTrue(withdrawn.equals(List.of(200, 409)) || withdrawn.equals(List.of(409, 200)), withdrawn.toString());
            assertEquals(withdrawn.get(0) == 200 ? "SPEAKING" : "WAITING", stage(w));
            assertEquals(withdrawn.get(0) != 200, holdsSeat(w));

            var c = submittedWriting(bank);
            request(c).andExpect(status().isOk());
            var chose = parallel(List.of(() -> code(staff(first, c, "invite", null)), () -> code(choose(c, far))));
            assertTrue(chose.equals(List.of(200, 409)) || chose.equals(List.of(409, 200)), chose.toString());
            assertEquals(chose.get(0) == 200 ? "SPEAKING" : "WAITING", stage(c));
            assertEquals(chose.get(0) != 200, holdsSeat(c));
        }
    }

    @Test
    void anotherHolderBlocksApprovalAndRequestedRowsComeFirst() throws Exception {
        var bank = speakingBank();
        var earlier = submittedWriting(bank);
        var later = submittedWriting(bank);
        long started = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 100);
        var booked = waiting(bank, started);
        request(later).andExpect(status().isOk());
        clock.set(Instant.now().plusSeconds(5));
        request(earlier).andExpect(status().isOk());
        clock.reset();
        var rows = body(asAdmin(get(ADMIN + "/grading?skill=SPEAKING&limit=100"), null)).get("data");
        var order = new java.util.ArrayList<Long>();
        rows.forEach(r -> order.add(r.get("attemptId").asLong()));
        assertTrue(order.indexOf(later.id()) < order.indexOf(earlier.id()), order.toString());
        assertTrue(order.indexOf(earlier.id()) < order.indexOf(booked.id()), order.toString());
        assertTrue(rows.get(order.indexOf(later.id())).hasNonNull("requestedAt"));
        assertTrue(rows.get(order.indexOf(booked.id())).get("requestedAt").isNull());

        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        staff(first, earlier, "claim", null).andExpect(status().isOk());
        for (String tail : new String[] {"invite", "decline"}) {
            staff(second, earlier, tail, null).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("placement_grade_claimed"));
        }
        // không phải người xin: vẫn phải giữ bài trước
        staff(second, booked, "invite", null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_grade_not_holder"));
    }

    @Test
    void onlyTheTakerAndGradersCanCall() throws Exception {
        var bank = speakingBank();
        var t = submittedWriting(bank);
        var other = submittedWriting(bank);
        String learner = register(newEmail(), PASSWORD).accessToken();
        for (var stranger : List.of(new Taker(t.id(), other.token(), null), new Taker(t.id(), "sai", null),
                new Taker(t.id(), null, null), new Taker(t.id(), null, learner))) {
            request(stranger).andExpect(status().isForbidden());
            withdraw(stranger).andExpect(status().isForbidden());
        }
        request(t).andExpect(status().isOk());
        String path = ADMIN + "/grading/" + t.id() + "/speaking/decline";
        mvc.perform(MockMvcRequestBuilders.post(path)).andExpect(status().isUnauthorized());
        for (var denied : new String[] {withRole("SUPPORT").accessToken(), learner}) {
            send(MockMvcRequestBuilders.post(path), denied).andExpect(status().isForbidden());
        }
        assertTrue(state(t).at("/live/speaking/requested").asBoolean());
    }

    @Test
    void writingWithoutSpeakingOnlyWaitsForGrading() throws Exception {
        var bank = writingBank();
        var t = submittedWriting(bank);
        expect(t, "GRADING", null, "GRADING");
        assertFalse(state(t).get("live").has("speaking"));
        request(t).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_locked"));
        withdraw(t).andExpect(status().isOk());
        choose(t, soonSession(2)).andExpect(status().isConflict());
        as(t, get(url(t, "/sessions")), null).andExpect(jsonPath("$.length()").value(0));
    }
}
