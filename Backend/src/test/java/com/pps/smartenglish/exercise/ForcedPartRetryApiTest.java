package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** D-210, FR-EX-10: Luyện ép làm lại theo part (bài Đọc không audio), đạt tích lũy, đếm N riêng từng part. */
class ForcedPartRetryApiTest extends ListeningTestSupport {

    private Account admin;

    /** Bài Đọc: bỏ audio và script, thêm passage. */
    private World reading() {
        var w = world("LOCKED", null);
        jdbc.update("update question_groups set audio_asset_id = null, transcript_html = null, passage_html = '<p>Bài đọc</p>' where bank_id = ?", w.bank());
        return w;
    }

    private void rule(World w, Map<String, Object> body) throws Exception {
        if (admin == null) {
            admin = withRole("ADMIN");
        }
        put("/api/admin/cms/banks/" + w.bank() + "/forced-listening", admin, body).andExpect(status().isOk());
    }

    private ResultActions start(Account u, World w, Object body) throws Exception {
        return postJson("/api/banks/" + w.bank() + "/attempts", u, body);
    }

    private long startParts(Account u, World w, Object... parts) throws Exception {
        return idOf(start(u, w, Map.of("partIds", List.of(parts))).andExpect(status().isCreated()), "id");
    }

    /** Nộp các câu chỉ số idx với cờ đúng/sai tương ứng. */
    private ResultActions submitOnly(Account u, World w, long attempt, int[] idx, boolean... correct) throws Exception {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < idx.length; i++) {
            list.add(Map.of("questionId", w.q()[idx[i]], "answer", Map.of("choiceId", correct[i] ? w.right()[idx[i]] : w.wrong()[idx[i]])));
        }
        return postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", list));
    }

    private JsonNode forced(ResultActions r) throws Exception {
        return json.readTree(r.andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("forced");
    }

    private Set<Long> questionIdsOf(Account u, World w) throws Exception {
        var bank = get("/api/banks/" + w.bank(), u, 200);
        var ids = new java.util.HashSet<Long>();
        bank.get("questions").forEach(q -> ids.add(q.get("id").asLong()));
        return ids;
    }

    @Test
    void retryShowsOnlySelectedPartAndRejectsAnswersOutsideIt() throws Exception {
        var w = reading();
        var u = student(0);
        submit(u, w, true, true, false, false);
        long a = startParts(u, w, w.g2());
        assertEquals(Set.of(w.q()[2], w.q()[3]), questionIdsOf(u, w));
        assertEquals(2, get("/api/banks/" + w.bank(), u, 200).get("groups").size(), "danh sách nhóm giữ nguyên");
        submitOnly(u, w, a, new int[] {0}, true).andExpect(status().isBadRequest());

        var f = forced(submitOnly(u, w, a, new int[] {2, 3}, true, true));
        assertTrue(f.get("partRetry").asBoolean());
        assertEquals(2, f.get("correctCount").asInt());
        assertEquals(2, f.get("totalCount").asInt());
        assertEquals(2, f.get("attemptNo").asInt());
        assertEquals(2, f.get("parts").size());
        assertTrue(f.at("/parts/1/inAttempt").asBoolean());
        assertFalse(f.at("/parts/0/inAttempt").asBoolean());
        assertEquals(2, f.at("/parts/0/correct").asInt(), "part không làm lần này lấy số của lượt trước");
        assertEquals(4, questionIdsOf(u, w).size(), "nộp xong thì GET bộ trả đủ câu");
        assertEquals(1, count("select count(*) from student_exercise_attempts where id = ? and part_retry", a));
    }

    @Test
    void partsPassAcrossAttemptsAndPassIsNeverLost() throws Exception {
        var w = reading();
        var u = student(0);
        rule(w, Map.of("groupThresholds", List.of(Map.of("groupId", w.g1(), "passPct", 100), Map.of("groupId", w.g2(), "passPct", 100))));
        assertFalse(submit(u, w, true, true, false, false).at("/forced/passed").asBoolean());
        long a = startParts(u, w, w.g2());
        var f = forced(submitOnly(u, w, a, new int[] {2, 3}, true, true));
        assertTrue(f.get("passed").asBoolean(), "part 1 đạt ở lượt 1, part 2 đạt ở lượt làm lại");
        assertTrue(f.at("/parts/0/passed").asBoolean());
        assertTrue(f.at("/parts/1/passed").asBoolean());
        assertTrue(submit(u, w, false, false, false, false).at("/forced/passed").asBoolean(), "lượt sau thấp hơn không mất đạt");
        assertFalse(submit(student(0), w, false, false, false, false).at("/forced/passed").asBoolean());
    }

    @Test
    void totalThresholdIgnoresPartRetryAttempts() throws Exception {
        var w = reading();
        var u = student(0);
        submit(u, w, false, false, false, false);
        long a = startParts(u, w, w.g1());
        assertFalse(forced(submitOnly(u, w, a, new int[] {0, 1}, true, true)).get("passed").asBoolean(), "100% của part không thay cho ngưỡng cả bài");
        assertTrue(submit(u, w, true, true, true, true).at("/forced/passed").asBoolean());
    }

    @Test
    void readingNeverGetsAHardQuestionList() throws Exception {
        var w = reading();
        var u = student(0);
        rule(w, Map.of("hintEveryN", 1, "wrongThreshold", 1));
        assertFalse(submit(u, w, false, false, false, false).at("/forced").has("hardQuestions"), "D-224: bài Đọc dùng gợi ý Cam, không có danh sách");
        long a = startParts(u, w, w.g1());
        assertFalse(forced(submitOnly(u, w, a, new int[] {0, 1}, false, false)).has("hardQuestions"));
    }

    @Test
    void hintCountIsPerAudioPart() throws Exception {
        var w = world("LOCKED", null);
        var u = student(0);
        rule(w, Map.of("hintEveryN", 2, "wrongThreshold", 1));
        assertFalse(submit(u, w, false, false, false, false).at("/forced").has("hardQuestions"));
        long a = startParts(u, w, w.g1());
        var f = forced(submitOnly(u, w, a, new int[] {0, 1}, false, false));
        assertEquals(2, f.get("hardQuestions").size(), "part 1 làm lần 2 thì tới mốc, part 2 mới một lần");
        f.get("hardQuestions").forEach(h -> assertTrue(h.get("questionId").asLong() == w.q()[0] || h.get("questionId").asLong() == w.q()[1]));
        long c = startParts(u, w, w.g1()); // part 1 làm lần 3: không tới mốc
        assertFalse(forced(submitOnly(u, w, c, new int[] {0, 1}, false, false)).has("hardQuestions"));
    }

    @Test
    void submitsPartByPartAndOverallAppearsOnlyWhenAllDone() throws Exception {
        var w = reading();
        var u = student(0);
        var before = get("/api/banks/" + w.bank() + "/forced-parts", u, 200);
        assertTrue(before.get("byPart").asBoolean());
        assertFalse(before.get("allDone").asBoolean());
        assertFalse(before.at("/parts/0/done").asBoolean());
        assertFalse(before.at("/parts/0").has("correct"));
        long a = startParts(u, w, w.g1());
        var f = forced(submitOnly(u, w, a, new int[] {0, 1}, true, true));
        assertTrue(f.get("byPart").asBoolean());
        assertFalse(f.get("allDone").asBoolean());
        assertFalse(f.has("overallCorrect"));
        assertFalse(f.has("passed"), "chưa đủ part và chưa từng đạt");
        assertFalse(f.at("/parts/1/done").asBoolean());
        assertEquals(2, f.get("parts").size());
        long b = startParts(u, w, w.g2());
        var g = forced(submitOnly(u, w, b, new int[] {2, 3}, true, false));
        assertTrue(g.get("allDone").asBoolean());
        assertEquals(3, g.get("overallCorrect").asInt());
        assertEquals(4, g.get("overallTotal").asInt());
        assertTrue(g.get("passed").asBoolean(), "75% >= 70% ghép từ hai lượt");
        assertEquals(1, g.at("/parts/0/attemptNo").asInt());
        assertTrue(get("/api/banks/" + w.bank() + "/forced-parts", u, 200).get("allDone").asBoolean());
    }

    @Test
    void xpOfTheBankIsGrantedOnceWhenTheLastPartIsSubmitted() throws Exception {
        var w = reading();
        var u = student(0);
        long a = startParts(u, w, w.g1());
        submitOnly(u, w, a, new int[] {0, 1}, true, true).andExpect(status().isOk());
        assertEquals(0, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE'", u.id()), "mới một part: chưa cấp XP của bộ");
        long b = startParts(u, w, w.g2());
        submitOnly(u, w, b, new int[] {2, 3}, true, true).andExpect(status().isOk());
        assertEquals(1, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE'", u.id()));
        assertEquals(1, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE_HIGH'", u.id()), "đủ part, 100%");
        long c = startParts(u, w, w.g1());
        submitOnly(u, w, c, new int[] {0, 1}, true, true).andExpect(status().isOk());
        assertEquals(1, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE'", u.id()), "không cấp hai lần");
        assertEquals(1, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE_HIGH'", u.id()));
    }

    @Test
    void readingHintsComeWithoutQuestionIdsAndOnlyFromTheThirdWrongAnswer() throws Exception {
        var w = reading();
        var u = student(0);
        for (int q = 0; q < 2; q++) {
            insert("question_hints", Map.of("question_id", w.q()[q], "sort_order", 1, "content", "Gợi ý số " + (q == 0 ? "B" : "A")));
        }
        insert("question_hints", Map.of("question_id", w.q()[0], "sort_order", 2, "content", "Gợi ý phụ"));
        for (int i = 0; i < 2; i++) {
            submit(u, w, false, true, true, true);
        }
        long open = startAttempt(u, w);
        assertEquals(0, get("/api/attempts/" + open + "/forced-hints", u, 200).get("hints").size(), "mới sai 2 lần");
        postJson("/api/attempts/" + open + "/submit", u, Map.of("answers", answers(w, false, true, true, true))).andExpect(status().isOk());
        long open2 = startAttempt(u, w);
        var hints = get("/api/attempts/" + open2 + "/forced-hints", u, 200);
        assertEquals(List.of("Gợi ý số B"), java.util.stream.StreamSupport.stream(hints.get("hints").spliterator(), false).map(JsonNode::asText).toList(),
                "chỉ gợi ý đầu của câu sai từ lần thứ 3");
        assertFalse(hints.toString().contains("questionId"));
        assertFalse(json.writeValueAsString(get("/api/banks/" + w.bank(), u, 200)).contains("Gợi ý số"), "GET bộ Luyện ép không gắn gợi ý vào câu");
        getJson("/api/attempts/" + open2 + "/hints", u).andExpect(status().isForbidden());
        getJson("/api/attempts/" + open2 + "/forced-hints", student(0)).andExpect(status().isNotFound());
        postJson("/api/attempts/" + open2 + "/submit", u, Map.of("answers", answers(w, true, true, true, true))).andExpect(status().isOk());
        assertEquals(0, get("/api/attempts/" + open2 + "/forced-hints", u, 200).get("hints").size(), "lượt đã nộp trả rỗng");
    }

    @Test
    void hasScriptTrueWhenPartHasTranscript() throws Exception {
        var w = world("LOCKED", null);
        var u = student(0);
        rule(w, Map.of("hintEveryN", 1, "wrongThreshold", 1));
        var f = submit(u, w, false, false, false, false).get("forced");
        assertEquals(4, f.get("hardQuestions").size());
        f.get("hardQuestions").forEach(h -> assertTrue(h.get("hasScript").asBoolean()));
    }

    @Test
    void selectingEveryPartIsAWholeAttempt() throws Exception {
        var w = reading();
        var u = student(0);
        submit(u, w, true, true, true, true);
        long a = startParts(u, w, w.g1(), w.g2(), w.g1());
        assertEquals(0, count("select count(*) from attempt_questions where attempt_id = ?", a));
        assertEquals(0, count("select count(*) from student_exercise_attempts where id = ? and part_retry", a));
        assertEquals(4, questionIdsOf(u, w).size());
    }

    @Test
    void childGroupsCountTowardTheirPartAndCannotBePicked() throws Exception {
        var w = reading();
        long child = insert("question_groups", Map.of("bank_id", w.bank(), "sort_order", 3, "title", "Nhóm con", "part_id", w.g1()));
        jdbc.update("update questions set group_id = ? where id = ?", child, w.q()[1]);
        var u = student(0);
        submit(u, w, true, true, true, true);
        start(u, w, Map.of("partIds", List.of(child))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.partIds").exists());
        long a = startParts(u, w, w.g1());
        assertEquals(Set.of(w.q()[0], w.q()[1]), questionIdsOf(u, w));
        var f = forced(submitOnly(u, w, a, new int[] {0, 1}, true, false));
        assertEquals(1, f.at("/parts/0/correct").asInt());
        assertEquals(2, f.at("/parts/0/total").asInt());
    }

    @Test
    void rejectsBadRequests() throws Exception {
        var w = reading();
        var u = student(0);
        submit(u, w, true, true, true, true);
        start(u, w, Map.of("partIds", List.of())).andExpect(status().isBadRequest());
        start(u, w, Map.of("partIds", List.of("a"))).andExpect(status().isBadRequest());
        start(u, w, Map.of("partIds", "1")).andExpect(status().isBadRequest());
        start(u, w, Map.of("partIds", java.util.stream.LongStream.rangeClosed(1, 51).boxed().toList())).andExpect(status().isBadRequest());
        var other = reading();
        start(u, w, Map.of("partIds", List.of(other.g1()))).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id = ? and submitted_at is null", u.id()));
        startParts(u, w, w.g1());
        start(u, w, Map.of("partIds", List.of(w.g2()))).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("attempt_in_progress"));

        var free = world("FREE", null);
        var v = student(0);
        submit(v, free, true, true, true, true);
        start(v, free, Map.of("partIds", List.of(free.g1()))).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("part_retry_not_available"));
    }

    @Test
    void resultNeverLeaksAnswersAndRetryGivesNoHighScoreReward() throws Exception {
        var w = reading();
        var u = student(0);
        submit(u, w, false, false, false, false);
        long a = startParts(u, w, w.g1());
        var res = submitOnly(u, w, a, new int[] {0, 1}, true, true).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String bad : new String[] {"isCorrect", "correctAnswer", "\"score\"", "maxScore", SECRET_EXPLANATION}) {
            assertFalse(res.contains(bad), bad + " trong " + res);
        }
        assertEquals(0, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE_HIGH'", u.id()), "lượt làm lại part không xét điểm cao");
    }
}
