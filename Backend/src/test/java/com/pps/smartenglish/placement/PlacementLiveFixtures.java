package com.pps.smartenglish.placement;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig.MutableClock;
import java.util.ArrayList;
import java.util.HashMap;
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

/** Đề 4 kỹ năng, ca thi và các bước của người làm bài (D-263). */
abstract class PlacementLiveFixtures extends PlacementFixtures {

    static final String ADMIN = "/api/admin/placement";
    static final String TOKEN = "X-Placement-Token";
    static final String SECRET_PROMPT = "ĐỀ VIẾT BÍ MẬT";
    static final String SECRET_PASSAGE = "BIỂU ĐỒ BÍ MẬT";
    static final String SPEAK_PROMPT = "ĐỀ NÓI BÍ MẬT";
    static final String SPEAK_PASSAGE = "THẺ GỢI Ý BÍ MẬT";
    static final String LISTEN_PROMPT = "CÂU NGHE BÍ MẬT";
    static final String ROOM = "https://meet.google.com/abc-ca-chung";

    @Autowired MutableClock clock;

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    /** writing, speaking, listening = 0 khi đề không có phần đó. */
    record Exam(long bank, long reading, long listening, long writing, long speaking) {}

    private long question(long bank, Map<String, Object> body) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), body).andExpect(status().isCreated()))
                .get("id").asLong();
    }

    private long group(long bank, String title, String passage) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"),
                Map.of("title", title, "passageHtml", "<p>" + passage + "</p>")).andExpect(status().isCreated())).get("id").asLong();
    }

    private Exam readingBank() throws Exception {
        long bank = publishedBank();
        return new Exam(bank, jdbc.queryForObject("select id from questions where bank_id = ? and skill = 'READING'", Long.class, bank), 0, 0, 0);
    }

    private Exam withWriting(Exam e) throws Exception {
        long group = group(e.bank(), "Writing", SECRET_PASSAGE);
        long id = question(e.bank(), Map.of("type", "WRITING", "prompt", SECRET_PROMPT, "groupId", group,
                "payload", Map.of("task", "Describe", "requiredWords", 150)));
        return new Exam(e.bank(), e.reading(), e.listening(), id, e.speaking());
    }

    private Exam withSpeaking(Exam e) throws Exception {
        long group = group(e.bank(), "Speaking", SPEAK_PASSAGE);
        long id = question(e.bank(), Map.of("type", "SPEAKING", "prompt", SPEAK_PROMPT, "groupId", group,
                "payload", Map.of("part", 2, "prompt", SPEAK_PROMPT, "cueCard", List.of("a"))));
        return new Exam(e.bank(), e.reading(), e.listening(), e.writing(), id);
    }

    private Exam withListening(Exam e) throws Exception {
        var rules = new ArrayList<Map<String, Object>>();
        for (String skill : new String[] {"READING", "LISTENING"}) {
            rules.add(Map.of("skill", skill, "minPercent", 0, "band", 3.0));
            rules.add(Map.of("skill", skill, "minPercent", 100, "band", 7.0));
        }
        asAdmin(MockMvcRequestBuilders.put(CMS + "/placement/band-rules"), Map.of("rules", rules)).andExpect(status().isOk());
        long id = question(e.bank(), Map.of("type", "CHOICE_ONE", "prompt", LISTEN_PROMPT, "skill", "LISTENING", "choices",
                List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false), Map.of("label", "B", "content", "Đúng", "isCorrect", true))));
        return new Exam(e.bank(), e.reading(), id, e.writing(), e.speaking());
    }

    /** Một câu Đọc (đúng là B) và một câu Viết. */
    Exam writingBank() throws Exception {
        return withWriting(readingBank());
    }

    /** Đọc, Viết, Nói. */
    Exam speakingBank() throws Exception {
        return withSpeaking(writingBank());
    }

    /** Đủ Nghe, Đọc, Viết, Nói. */
    Exam fullBank() throws Exception {
        return withListening(speakingBank());
    }

    record Link(long id, String token) {}

    Map<String, Object> sessionBody(long bank) {
        return new HashMap<>(Map.of("name", "Ca thử", "testId", bank));
    }

    Link session(long bank, Map<String, Object> extra) throws Exception {
        var req = sessionBody(bank);
        req.putAll(extra);
        var created = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), req).andExpect(status().isCreated()));
        return new Link(created.get("id").asLong(), created.get("url").asText().split("link=")[1]);
    }

    /** Không giới hạn số người. */
    Link session(long bank) throws Exception {
        return session(bank, Map.of("maxUses", 0));
    }

    /** Người làm bài: token khách hoặc tài khoản. */
    record Taker(long id, String token, String bearer) {}

    Map<String, Object> startBody(long bank, String linkToken) {
        var req = new HashMap<String, Object>(PlacementStartBody.of(bank));
        if (linkToken != null) {
            req.put("linkToken", linkToken);
        }
        return req;
    }

    Taker guest(long bank, String linkToken) throws Exception {
        var started = body(post(PL, startBody(bank, linkToken), newIp()).andExpect(status().isCreated()));
        return new Taker(started.get("attemptId").asLong(), started.get("guestToken").asText(), null);
    }

    Taker guest(Exam e) throws Exception {
        return guest(e.bank(), session(e.bank()).token());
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

    /** Kỹ năng đang tới lượt; rỗng khi đã xong hết. */
    String current(Taker t) throws Exception {
        for (var step : state(t).at("/live/steps")) {
            if ("CURRENT".equals(step.get("status").asText())) {
                return step.get("skill").asText();
            }
        }
        return "";
    }

    ResultActions start(Taker t, String skill) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/steps/" + skill + "/start")), null);
    }

    ResultActions draft(Taker t, String skill, Object body) throws Exception {
        return as(t, put(url(t, "/steps/" + skill + "/draft")), body);
    }

    ResultActions submit(Taker t, String skill, Object body) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/steps/" + skill + "/submit")), body);
    }

    ResultActions finishSpeaking(Taker t) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/speaking/finish")), null);
    }

    ResultActions defer(Taker t) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/speaking/defer")), null);
    }

    ResultActions speakingPaper(Taker t) throws Exception {
        return as(t, get(url(t, "/speaking")), null);
    }

    static Object texts(Exam e, String text) {
        return Map.of("answers", List.of(Map.of("questionId", e.writing(), "text", text)));
    }

    /** Chọn đáp án B của câu tự chấm. */
    Object right(long question) {
        long choice = jdbc.queryForObject("select id from question_choices where question_id = ? and label = 'B'", Long.class, question);
        return Map.of("answers", List.of(Map.of("questionId", question, "answer", Map.of("choiceId", choice))));
    }

    /** Làm xong phần đang tới lượt. */
    void complete(Taker t, Exam e) throws Exception {
        String skill = current(t);
        if (skill.equals("SPEAKING")) {
            finishSpeaking(t).andExpect(status().isOk());
            return;
        }
        start(t, skill).andExpect(status().isOk());
        Object answers = switch (skill) {
            case "WRITING" -> texts(e, "Một bài viết ngắn");
            case "LISTENING" -> right(e.listening());
            default -> right(e.reading());
        };
        submit(t, skill, answers).andExpect(status().isOk());
    }

    /** Làm tới khi phần skill đang tới lượt; "" = làm hết. */
    void walkTo(Taker t, Exam e, String skill) throws Exception {
        for (int i = 0; i < 6 && !current(t).equals(skill); i++) {
            complete(t, e);
        }
    }

    String grading(Taker t) {
        return ADMIN + "/grading/" + t.id();
    }

    /** Giáo viên (admin) nhận rồi lưu band của một kỹ năng. */
    void grade(Taker t, String skill, double band) throws Exception {
        String base = grading(t) + (skill.equals("SPEAKING") ? "/speaking" : "");
        asAdmin(MockMvcRequestBuilders.post(base + "/claim"), null).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.put(grading(t) + "/" + skill.toLowerCase()), Map.of("band", band)).andExpect(status().isOk());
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
