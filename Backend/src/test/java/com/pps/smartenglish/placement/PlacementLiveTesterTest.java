package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-262 đợt 2: lộ đề khi đề bị sửa lúc đang mở, IDOR giữa khách và học viên, token cũ, đua thu hồi link (đặc tả 15.3–15.7). */
@Import(MutableClockConfig.class)
class PlacementLiveTesterTest extends PlacementLiveFixtures {

    private String startDefault(long bank) throws Exception {
        return body(post(PL, startBody(bank, null), newIp()).andExpect(status().isCreated())).toString();
    }

    private long writingQuestion(long bank, long group, String prompt) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), Map.of("type", "WRITING", "prompt", prompt,
                "groupId", group, "payload", Map.of("task", SECRET_PROMPT, "requiredWords", 150))).andExpect(status().isCreated()))
                .get("id").asLong();
    }

    /** Xóa câu Viết cuối (hoặc tạo nhóm trước khi thêm câu) thì đoạn văn của nhóm Viết không được hiện ở đường mặc định. */
    @Test
    void writingGroupStaysHiddenWhenItsLastQuestionIsRemoved() throws Exception {
        var bank = writingBank();
        asAdmin(delete(CMS + "/questions/" + bank.writing()), null).andExpect(status().is2xxSuccessful());
        String started = startDefault(bank.bank());
        assertFalse(started.contains(SECRET_PASSAGE), started);
    }

    /** Lúc đề đang mở có thể thêm câu Viết vào Part hoặc nhóm của phần Đọc (chỉ bị chặn khi xuất bản lại): câu và nhóm con vẫn phải ẩn. */
    @Test
    void writingAddedInsideReadingPartIsNotLeaked() throws Exception {
        long bank = publishedBank();
        long part = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"),
                Map.of("title", "Part Đọc", "passageHtml", "<p>bài đọc</p>")).andExpect(status().isCreated())).get("id").asLong();
        long reading = jdbc.queryForObject("select id from questions where bank_id = ? and skill = 'READING'", Long.class, bank);
        long readingChild = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"),
                Map.of("title", "Con đọc", "partId", part)).andExpect(status().isCreated())).get("id").asLong();
        jdbc.update("update questions set group_id = ? where id = ?", readingChild, reading);
        long writingChild = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"),
                Map.of("title", SECRET_PASSAGE, "partId", part)).andExpect(status().isCreated())).get("id").asLong();
        writingQuestion(bank, writingChild, SECRET_PROMPT);
        writingQuestion(bank, readingChild, SECRET_PROMPT + " 2");
        String started = startDefault(bank);
        assertTrue(started.contains("bài đọc") && started.contains("Con đọc"), started);
        assertFalse(started.contains(SECRET_PROMPT) || started.contains(SECRET_PASSAGE), started);
        String viaLink = body(post(PL, startBody(bank, link(bank, 0).token()), newIp()).andExpect(status().isCreated())).toString();
        assertFalse(viaLink.contains(SECRET_PROMPT) || viaLink.contains(SECRET_PASSAGE), viaLink);
    }

    private List<Integer> touchAll(Taker t, Writing bank, long session) throws Exception {
        var empty = Map.of("answers", List.of());
        return List.of(code(as(t, get(url(t, "")), null)), code(as(t, put(url(t, "/draft")), empty)),
                code(as(t, MockMvcRequestBuilders.post(url(t, "/submit")), empty)), code(as(t, get(url(t, "/sessions")), null)),
                code(choose(t, session)), code(startWriting(t)), code(as(t, put(url(t, "/writing/draft")), texts(bank, "kẻ lạ"))),
                code(as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, "kẻ lạ"))),
                code(as(t, MockMvcRequestBuilders.post(url(t, "/speaking/request")), null)),
                code(as(t, delete(url(t, "/speaking/request")), null)));
    }

    @Test
    void learnerAndGuestCannotTouchEachOthersAttempt() throws Exception {
        var bank = writingBank();
        String token = link(bank.bank(), 0).token();
        long session = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 10);
        var guest = guest(bank.bank(), token);
        submitAuto(guest, bank);
        startWriting(guest).andExpect(status().isOk());
        String owner = register(newEmail(), "Passw0rd!").accessToken();
        String stranger = register(newEmail(), "Passw0rd!").accessToken();
        long mine = body(send(json(MockMvcRequestBuilders.post(PL), startBody(bank.bank(), token)), owner).andExpect(status().isCreated()))
                .get("attemptId").asLong();
        var forbidden = java.util.Collections.nCopies(10, 403);
        var hidden = java.util.Collections.nCopies(10, 404);
        assertEquals(forbidden, touchAll(new Taker(guest.id(), null, owner), bank, session));
        assertEquals(forbidden, touchAll(new Taker(guest.id(), null, null), bank, session));
        assertEquals(hidden, touchAll(new Taker(mine, guest.token(), null), bank, session));
        assertEquals(hidden, touchAll(new Taker(mine, null, stranger), bank, session));
        assertEquals("WRITING", stage(guest));
        assertEquals(0, jdbc.queryForObject("select count(*) from placement_attempts where writing_draft::text like '%kẻ lạ%'", Integer.class));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, Object body) throws Exception {
        return req.contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    @Test
    void oldDeviceLosesEveryActionAfterResumeAndCannotOverwriteTheEssay() throws Exception {
        var bank = writingBank();
        long session = session(Instant.now().minusSeconds(60), Instant.now().plusSeconds(900), 10);
        var old = guest(bank.bank(), link(bank.bank(), 0).token());
        submitAuto(old, bank);
        startWriting(old).andExpect(status().isOk());
        String code = state(old).at("/live/code").asText();
        String phone = jdbc.queryForObject("select phone from placement_attempts where id = ?", String.class, old.id());
        var fresh = new Taker(old.id(), body(post("/api/placement/resume", Map.of("phone", phone, "code", code), newIp())
                .andExpect(status().isOk())).get("guestToken").asText(), null);
        as(fresh, put(url(fresh, "/writing/draft")), texts(bank, "máy mới")).andExpect(status().isOk());
        assertEquals(java.util.Collections.nCopies(10, 403), touchAll(old, bank, session));
        assertEquals("máy mới", jdbc.queryForObject("select writing_draft->0->>'text' from placement_attempts where id = ?", String.class, old.id()));
    }

    /** used_count không bị ghi đè khi thu hồi đúng lúc nhiều người bắt đầu. */
    @Test
    void revokeRacingStartsKeepsTheUseCount() throws Exception {
        var bank = writingBank();
        for (int round = 0; round < 5; round++) {
            var link = link(bank.bank(), 0);
            var calls = new ArrayList<Callable<Integer>>();
            for (int i = 0; i < 6; i++) {
                calls.add(() -> code(post(PL, startBody(bank.bank(), link.token()), newIp())));
            }
            calls.add(() -> code(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links/" + link.id() + "/revoke"), null)));
            var codes = parallel(calls);
            assertTrue(codes.stream().allMatch(c -> c == 201 || c == 404 || c == 200), codes.toString());
            assertEquals(jdbc.queryForObject("select count(*) from placement_attempts where link_id = ?", Integer.class, link.id()),
                    jdbc.queryForObject("select used_count from placement_links where id = ?", Integer.class, link.id()));
            post(PL, startBody(bank.bank(), link.token()), newIp()).andExpect(status().isNotFound());
        }
    }

    /** Ngày ngoài tầm của timestamptz là lỗi nhập, không phải lỗi máy chủ. */
    @Test
    void datesBeyondTheDatabaseRangeAreInputErrors() throws Exception {
        long bank = publishedBank();
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), Map.of("testId", bank, "expiresAt", "+999999-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"),
                Map.of("startsAt", Instant.now().toString(), "entryUntil", "+999999-01-01T00:00:00Z")).andExpect(status().isBadRequest());
    }
}
