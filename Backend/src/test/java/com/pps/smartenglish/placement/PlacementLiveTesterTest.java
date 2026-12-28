package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-262, D-263: lộ đề khi đề bị sửa lúc đang mở, IDOR, token cũ, đua đóng ca, ngày ngoài tầm. */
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
        var e = writingBank();
        asAdmin(delete(CMS + "/questions/" + e.writing()), null).andExpect(status().is2xxSuccessful());
        String started = startDefault(e.bank());
        assertFalse(started.contains(SECRET_PASSAGE), started);
    }

    /** Đề đang mở từ trước issue #265 có thể có câu Viết trong Part hoặc nhóm của phần Đọc (nay bị chặn lúc sửa): vẫn phải ẩn. */
    @Test
    void writingAddedInsideReadingPartIsNotLeaked() throws Exception {
        long bank = publishedBank();
        jdbc.update("update question_banks set status = 'DRAFT' where id = ?", bank);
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
        jdbc.update("update question_banks set status = 'PUBLISHED' where id = ?", bank);
        String started = startDefault(bank);
        assertTrue(started.contains("bài đọc") && started.contains("Con đọc"), started);
        assertFalse(started.contains(SECRET_PROMPT) || started.contains(SECRET_PASSAGE), started);
        var viaLink = guest(bank, session(bank).token());
        String part1 = body(start(viaLink, "READING").andExpect(status().isOk())).toString();
        assertFalse(part1.contains(SECRET_PROMPT) || part1.contains(SECRET_PASSAGE), part1);
    }

    private List<Integer> touchAll(Taker t, Exam e) throws Exception {
        var empty = Map.of("answers", List.of());
        return List.of(code(as(t, get(url(t, "")), null)), code(as(t, put(url(t, "/draft")), empty)),
                code(as(t, MockMvcRequestBuilders.post(url(t, "/submit")), empty)), code(speakingPaper(t)), code(finishSpeaking(t)),
                code(defer(t)), code(start(t, "READING")), code(draft(t, "READING", empty)), code(submit(t, "READING", empty)),
                code(submit(t, "WRITING", texts(e, "kẻ lạ"))));
    }

    @Test
    void learnerAndGuestCannotTouchEachOthersAttempt() throws Exception {
        var e = speakingBank();
        var link = session(e.bank());
        var guest = guest(e.bank(), link.token());
        String owner = register(newEmail(), "Passw0rd!").accessToken();
        String stranger = register(newEmail(), "Passw0rd!").accessToken();
        long mine = body(send(MockMvcRequestBuilders.post(PL).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(startBody(e.bank(), link.token()))), owner).andExpect(status().isCreated()))
                .get("attemptId").asLong();
        var forbidden = java.util.Collections.nCopies(10, 403);
        var hidden = java.util.Collections.nCopies(10, 404);
        assertEquals(forbidden, touchAll(new Taker(guest.id(), null, owner), e));
        assertEquals(forbidden, touchAll(new Taker(guest.id(), null, null), e));
        assertEquals(hidden, touchAll(new Taker(mine, guest.token(), null), e));
        assertEquals(hidden, touchAll(new Taker(mine, null, stranger), e));
        assertEquals("SPEAKING", current(guest));
    }

    @Test
    void oldDeviceLosesEveryActionAfterResumeAndCannotOverwriteTheEssay() throws Exception {
        var e = writingBank();
        var old = guest(e);
        walkTo(old, e, "WRITING");
        start(old, "WRITING").andExpect(status().isOk());
        String code = state(old).at("/live/code").asText();
        String phone = jdbc.queryForObject("select phone from placement_attempts where id = ?", String.class, old.id());
        var fresh = new Taker(old.id(), body(post("/api/placement/resume", Map.of("phone", phone, "code", code), newIp())
                .andExpect(status().isOk())).get("guestToken").asText(), null);
        draft(fresh, "WRITING", texts(e, "máy mới")).andExpect(status().isOk());
        assertEquals(java.util.Collections.nCopies(10, 403), touchAll(old, e));
        assertEquals("máy mới", jdbc.queryForObject("select draft->0->>'text' from placement_steps where attempt_id = ?"
                + " and skill = 'WRITING'", String.class, old.id()));
    }

    /** used_count không bị ghi đè khi đóng ca đúng lúc nhiều người bắt đầu. */
    @Test
    void closeRacingStartsKeepsTheUseCount() throws Exception {
        var e = writingBank();
        for (int round = 0; round < 5; round++) {
            var link = session(e.bank());
            var calls = new ArrayList<Callable<Integer>>();
            for (int i = 0; i < 6; i++) {
                calls.add(() -> code(post(PL, startBody(e.bank(), link.token()), newIp())));
            }
            calls.add(() -> code(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + link.id() + "/close"), null)));
            var codes = parallel(calls);
            assertTrue(codes.stream().allMatch(c -> c == 201 || c == 404 || c == 200), codes.toString());
            assertEquals(jdbc.queryForObject("select count(*) from placement_attempts where link_id = ?", Integer.class, link.id()),
                    jdbc.queryForObject("select used_count from placement_links where id = ?", Integer.class, link.id()));
            post(PL, startBody(e.bank(), link.token()), newIp()).andExpect(status().isNotFound());
        }
    }

    /** Ngày ngoài tầm của timestamptz là lỗi nhập, không phải lỗi máy chủ. */
    @Test
    void datesBeyondTheDatabaseRangeAreInputErrors() throws Exception {
        long bank = publishedBank();
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"),
                Map.of("name", "x", "testId", bank, "expiresAt", "+999999-01-01T00:00:00Z")).andExpect(status().isBadRequest());
    }
}
