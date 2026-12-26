package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-263 (17.2, 17.4, 17.7): đồng thời giữa khách, giáo viên và quản trị ca; chỗ cuối; dấu hẹn lại; quyền; người giữ cũ. */
@Import(MutableClockConfig.class)
class PlacementSpeakingRequestTesterTest extends PlacementLiveFixtures {

    private static final String ROOM = "https://meet.example.com/phong-rieng";

    private int request(Taker t) throws Exception {
        return code(as(t, MockMvcRequestBuilders.post(url(t, "/speaking/request")), null));
    }

    private int withdraw(Taker t) throws Exception {
        return code(as(t, delete(url(t, "/speaking/request")), null));
    }

    private int staff(Account who, HttpMethod method, Taker t, String tail, Object body) throws Exception {
        var req = MockMvcRequestBuilders.request(method, ADMIN + "/grading/" + t.id() + "/speaking" + tail);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return code(send(req, who.accessToken()));
    }

    private int staff(Account who, Taker t, String tail) throws Exception {
        return staff(who, HttpMethod.POST, t, tail, null);
    }

    private long future(int capacity) throws Exception {
        return session(Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200), capacity);
    }

    private long booked(long session) {
        return count("select count(*) from placement_attempts where session_id = ?", session);
    }

    private String adminStatus(Taker t) throws Exception {
        return body(asAdmin(get(ADMIN + "/results/" + t.id()), null)).get("status").asText();
    }

    /** Người giữ chỗ cuối được duyệt đúng lúc nhiều người khác giành chỗ đó: không vượt số chỗ, chỗ trống dùng lại được. */
    @Test
    void approvalWhileOthersRaceForTheLastSeatNeverOverbooks() throws Exception {
        var bank = speakingBank();
        var teacher = withRole("TEACHER");
        for (int round = 0; round < 4; round++) {
            long only = future(1);
            var holder = submittedWriting(bank);
            choose(holder, only).andExpect(status().isOk());
            assertEquals(200, request(holder));
            var rivals = List.of(submittedWriting(bank), submittedWriting(bank), submittedWriting(bank));
            var calls = new ArrayList<Callable<Integer>>();
            calls.add(() -> staff(teacher, holder, "/invite"));
            for (var r : rivals) {
                calls.add(() -> code(choose(r, only)));
            }
            var codes = parallel(calls);
            assertEquals(200, codes.get(0));
            assertTrue(codes.stream().allMatch(c -> c == 200 || c == 409), codes.toString());
            long won = codes.subList(1, 4).stream().filter(c -> c == 200).count();
            assertTrue(won <= 1, codes.toString());
            assertEquals(won, booked(only));
            if (won == 0) {
                choose(rivals.get(0), only).andExpect(status().isOk());
            }
        }
    }

    /** Mọi thao tác trên cùng một lượt và ca cùng lúc: không lỗi 5xx, không khóa chết, trạng thái cuối nhất quán. */
    @Test
    void everyActorAtOnceNeverDeadlocksAndEndsConsistent() throws Exception {
        var bank = speakingBank();
        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        for (int round = 0; round < 8; round++) {
            long held = future(2);
            long other = future(1);
            var t = submittedWriting(bank);
            choose(t, held).andExpect(status().isOk());
            assertEquals(200, request(t));
            boolean cancel = round % 2 == 0;
            var codes = parallel(List.of(
                    () -> staff(first, t, "/invite"),
                    () -> staff(second, t, "/invite"),
                    () -> staff(second, t, "/decline"),
                    () -> withdraw(t),
                    () -> request(t),
                    () -> code(choose(t, other)),
                    () -> code(asAdmin(delete(ADMIN + "/sessions/" + held + "/attempts/" + t.id()), null)),
                    () -> cancel ? code(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + held + "/cancel"), null))
                            : code(asAdmin(put(ADMIN + "/sessions/" + held), Map.of("startsAt", Instant.now().plusSeconds(1800).toString(),
                                    "entryUntil", Instant.now().plusSeconds(5400).toString(), "capacity", 1)))));
            assertTrue(codes.stream().allMatch(c -> c < 500), codes.toString());

            var live = state(t).get("live");
            boolean invited = live.at("/speaking/invited").asBoolean();
            boolean requested = live.at("/speaking/requested").asBoolean();
            assertFalse(invited && requested);
            assertEquals(invited || requested, "SPEAKING".equals(live.get("stage").asText()), live.toString());
            if (invited) {
                assertTrue(live.get("session").isNull() || live.at("/session/id").isNull(), "được duyệt mà còn giữ chỗ ở ca tương lai: " + live);
            }
            assertTrue(booked(held) + booked(other) <= 1);
            String expected = switch (live.get("stage").asText()) {
                case "CHOOSE_SESSION" -> "NEED_SESSION";
                case "WAITING" -> "BOOKED";
                default -> live.get("stage").asText();
            };
            assertEquals(expected, adminStatus(t));
        }
    }

    /** Dấu hẹn lại và đúng giây mở ca: chặng của khách, trạng thái quản trị và hàng chờ vẫn khớp. */
    @Test
    void declinedMarkAndExactStartKeepStageAndAdminStatusInStep() throws Exception {
        var bank = speakingBank();
        var t = submittedWriting(bank);
        long session = future(5);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        clock.set(now);
        long[] offsets = {-1, 0, 1}; // mili giây so với giờ mở ca
        var wrong = new ArrayList<String>();
        for (boolean declined : new boolean[] {false, true}) {
            for (boolean cancelled : new boolean[] {false, true}) {
                for (long offset : offsets) {
                    jdbc.update("update placement_sessions set starts_at = ?, status = ? where id = ?",
                            Timestamp.from(now.minusMillis(offset)), cancelled ? "CANCELLED" : "OPEN", session);
                    jdbc.update("update placement_attempts set session_id = ?, speaking_declined_at = ? where id = ?", session,
                            declined ? Timestamp.from(now) : null, t.id());
                    var live = state(t).get("live");
                    String actual = live.get("stage").asText() + "/" + live.get("sessionIssue").asText() + "/" + adminStatus(t);
                    String expected = cancelled ? "CHOOSE_SESSION/CANCELLED/NEED_SESSION"
                            : offset < 0 ? "WAITING/" + (declined ? "DECLINED" : "null") + "/BOOKED" : "SPEAKING/null/SPEAKING";
                    boolean queued = false;
                    for (var row : body(asAdmin(get(ADMIN + "/grading?limit=100&skill=SPEAKING"), null)).get("data")) {
                        queued |= row.get("attemptId").asLong() == t.id();
                    }
                    if (!expected.equals(actual) || queued != expected.startsWith("SPEAKING")) {
                        wrong.add("hẹn lại=" + declined + " hủy=" + cancelled + " lệch=" + offset + " -> " + actual + " hàng chờ=" + queued);
                    }
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    /** NFR-SEC-08: thiếu placement.grade thì không duyệt, hẹn lại; link phòng của ca không tới khách chưa được mời ở mọi phản hồi. */
    @Test
    void sessionRoomStaysHiddenAndOnlyGradersAct() throws Exception {
        var bank = speakingBank();
        long session = future(5);
        asAdmin(MockMvcRequestBuilders.patch(ADMIN + "/sessions/" + session + "/room"), Map.of("roomUrl", ROOM)).andExpect(status().isOk());
        var t = submittedWriting(bank);
        var responses = new ArrayList<String>();
        responses.add(choose(t, session).andReturn().getResponse().getContentAsString());
        responses.add(as(t, MockMvcRequestBuilders.post(url(t, "/speaking/request")), null).andReturn().getResponse().getContentAsString());
        responses.add(as(t, get(url(t, "/sessions")), null).andReturn().getResponse().getContentAsString());
        responses.add(as(t, get(url(t, "/speaking")), null).andReturn().getResponse().getContentAsString());
        responses.add(as(t, delete(url(t, "/speaking/request")), null).andReturn().getResponse().getContentAsString());
        responses.add(state(t).toString());
        assertTrue(responses.stream().noneMatch(r -> r.contains("phong-rieng")), responses.toString());

        assertEquals(200, request(t));
        for (String role : new String[] {"SUPPORT", "TEACHING_ASSISTANT"}) {
            var denied = withRole(role);
            assertEquals(403, staff(denied, t, "/invite"), role);
            assertEquals(403, staff(denied, t, "/decline"), role);
        }
        assertTrue(state(t).at("/live/speaking/requested").asBoolean());
    }

    /**
     * Giáo viên A nhận chấm người đang xin thi ngay, khách đổi ý chọn ca: tới giờ ca, giáo viên B phải mời được.
     * Lượt không còn ở chặng Nói mà A vẫn giữ thì dòng biến mất khỏi hàng chờ của A và khóa B.
     */
    @Test
    void holderIsFreedWhenTheLearnerLeavesTheQueue() throws Exception {
        var bank = speakingBank();
        var a = withRole("TEACHER");
        var b = withRole("TEACHER");
        var t = submittedWriting(bank);
        assertEquals(200, request(t));
        assertEquals(200, staff(a, t, "/claim"));
        long session = future(5);
        choose(t, session).andExpect(status().isOk());
        assertEquals("WAITING", stage(t));

        clock.set(Instant.now().plusSeconds(3700));
        assertEquals("SPEAKING", stage(t));
        assertEquals(200, staff(b, t, "/claim"));
    }

    /** Chấm thẳng người xin thi ngay mà không bấm Duyệt (16.4 cho phép): chỗ ở ca tương lai cũng phải trống lại. */
    @Test
    void gradingAPendingRequestWithoutInvitingFreesTheFutureSeat() throws Exception {
        var bank = speakingBank();
        var teacher = withRole("TEACHER");
        long only = future(1);
        var t = submittedWriting(bank);
        choose(t, only).andExpect(status().isOk());
        assertEquals(200, request(t));
        assertEquals(200, staff(teacher, t, "/claim"));
        assertEquals(200, staff(teacher, HttpMethod.PUT, t, "", Map.of("band", 6)));
        assertEquals("GRADING", stage(t));

        choose(submittedWriting(bank), only).andExpect(status().isOk());
    }
}
