package com.pps.smartenglish.placement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Đề có phần Viết, link, ca và các bước của người làm bài (D-262 đợt 2). */
abstract class PlacementLiveFixtures extends PlacementFixtures {

    static final String ADMIN = "/api/admin/placement";
    static final String TOKEN = "X-Placement-Token";
    static final String SECRET_PROMPT = "ĐỀ VIẾT BÍ MẬT";
    static final String SECRET_PASSAGE = "BIỂU ĐỒ BÍ MẬT";

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    record Writing(long bank, long reading, long writing) {}

    /** Một câu Đọc (đúng là B) và một câu Viết nằm trong nhóm có bài riêng. */
    Writing writingBank() throws Exception {
        long bank = publishedBank();
        long group = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"),
                Map.of("title", "Writing", "passageHtml", "<p>" + SECRET_PASSAGE + "</p>")).andExpect(status().isCreated())).get("id").asLong();
        long writing = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), Map.of("type", "WRITING", "prompt", SECRET_PROMPT,
                "groupId", group, "payload", Map.of("task", "Describe", "requiredWords", 150))).andExpect(status().isCreated()))
                .get("id").asLong();
        long reading = jdbc.queryForObject("select id from questions where bank_id = ? and skill = 'READING'", Long.class, bank);
        return new Writing(bank, reading, writing);
    }

    static final String SPEAK_PROMPT = "ĐỀ NÓI BÍ MẬT";
    static final String SPEAK_PASSAGE = "THẺ GỢI Ý BÍ MẬT";

    /** Đề Viết thêm một câu Nói nằm trong nhóm có thẻ gợi ý riêng. */
    Writing speakingBank() throws Exception {
        var bank = writingBank();
        long group = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank.bank() + "/groups"),
                Map.of("title", "Speaking", "passageHtml", "<p>" + SPEAK_PASSAGE + "</p>")).andExpect(status().isCreated()))
                .get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank.bank() + "/questions"), Map.of("type", "SPEAKING",
                "prompt", SPEAK_PROMPT, "groupId", group, "payload", Map.of("part", 2, "prompt", SPEAK_PROMPT, "cueCard", List.of("a"))))
                .andExpect(status().isCreated());
        return bank;
    }

    record Link(long id, String token) {}

    Link link(long bank, Integer maxUses) throws Exception {
        var req = new java.util.HashMap<String, Object>(Map.of("testId", bank));
        if (maxUses != null) {
            req.put("maxUses", maxUses);
        }
        var created = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), req).andExpect(status().isCreated()));
        return new Link(created.get("id").asLong(), created.get("url").asText().split("link=")[1]);
    }

    long session(Instant startsAt, Instant entryUntil, int capacity) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"),
                Map.of("startsAt", startsAt.toString(), "entryUntil", entryUntil.toString(), "capacity", capacity))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    long soonSession(int capacity) throws Exception {
        return session(Instant.now().plusSeconds(300), Instant.now().plusSeconds(900), capacity);
    }

    /** Người làm bài: token khách hoặc tài khoản. */
    record Taker(long id, String token, String bearer) {}

    Map<String, Object> startBody(long bank, String linkToken) {
        var req = new java.util.HashMap<String, Object>(PlacementStartBody.of(bank));
        if (linkToken != null) {
            req.put("linkToken", linkToken);
        }
        return req;
    }

    Taker guest(long bank, String linkToken) throws Exception {
        var started = body(post(PL, startBody(bank, linkToken), newIp()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);
    }

    ResultActions as(Taker t, MockHttpServletRequestBuilder req, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        if (t.token() != null) {
            req.header(TOKEN, t.token());
        }
        return t.bearer() == null ? mvc.perform(req) : send(req, t.bearer());
    }

    String url(Taker t, String tail) {
        return PL + "/" + t.id() + tail;
    }

    JsonNode state(Taker t) throws Exception {
        return body(as(t, get(url(t, "")), null).andExpect(status().isOk()));
    }

    String stage(Taker t) throws Exception {
        return state(t).at("/live/stage").asText();
    }

    void submitAuto(Taker t, Writing bank) throws Exception {
        long correct = jdbc.queryForObject("select id from question_choices where question_id = ? and label = 'B'", Long.class,
                bank.reading());
        as(t, MockMvcRequestBuilders.post(url(t, "/submit")),
                Map.of("answers", List.of(Map.of("questionId", bank.reading(), "answer", Map.of("choiceId", correct)))))
                .andExpect(status().isOk());
    }

    ResultActions choose(Taker t, long session) throws Exception {
        return as(t, put(url(t, "/session")), Map.of("sessionId", session));
    }

    ResultActions startWriting(Taker t) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/writing/start")), null);
    }

    static Object texts(Writing bank, String text) {
        return Map.of("answers", List.of(Map.of("questionId", bank.writing(), "text", text)));
    }

    /** Lượt qua link đã nộp phần tự chấm và nộp Viết; chưa chọn ca. */
    Taker submittedWriting(Writing bank) throws Exception {
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        submitAuto(t, bank);
        write(t, bank, "Một bài viết ngắn");
        return t;
    }

    void write(Taker t, Writing bank, String text) throws Exception {
        startWriting(t).andExpect(status().isOk());
        as(t, MockMvcRequestBuilders.post(url(t, "/writing/submit")), texts(bank, text)).andExpect(status().isOk());
    }

    /** Chạy đồng thời, trả mã HTTP của từng lời gọi. */
    static List<Integer> parallel(List<Callable<Integer>> calls) throws Exception {
        var pool = Executors.newFixedThreadPool(calls.size());
        try {
            var codes = new ArrayList<Integer>();
            for (var f : pool.invokeAll(calls)) {
                codes.add(f.get());
            }
            return codes;
        } finally {
            pool.shutdownNow();
        }
    }

    static int code(ResultActions r) {
        return r.andReturn().getResponse().getStatus();
    }
}
