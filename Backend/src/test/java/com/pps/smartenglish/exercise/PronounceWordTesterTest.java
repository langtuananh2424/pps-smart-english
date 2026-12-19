package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester D-240 (FR-AI-05, FR-EX-04): câu Đọc to từ ngoài luồng chính của PronounceWordApiTest. Ranh giới tin cậy (điểm do máy
 * khách gửi), bài sai định dạng không gây 500, kiểm tra từng câu (thử lại), đề đầu vào / đề luyện tập / đổi dạng ở bộ chế độ thi,
 * sửa câu không chấm lại, phân quyền CMS và lượt của người khác.
 */
class PronounceWordTesterTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";
    private static final String CAT = "K AE T";

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions patch(String url, Account a, Object body) throws Exception {
        return send(MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)),
                a.accessToken());
    }

    private ResultActions createWord(Account admin, long bank, Map<String, Object> payload) throws Exception {
        return postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", payload));
    }

    private long word(Account admin, long bank, String word) throws Exception {
        return body(createWord(admin, bank, Map.of("word", word)).andExpect(status().isCreated())).get("id").asLong();
    }

    /** Câu trả lời hợp lệ về hình thức cho từ "cat": điểm cả từ và điểm từng âm K AE T. */
    private static Map<String, Object> catAnswer(int score, int k, int ae, int t) {
        return Map.of("score", score, "phones", List.of(
                Map.of("phone", "K", "score", k), Map.of("phone", "AE", "score", ae), Map.of("phone", "T", "score", t)));
    }

    private static Map<String, Object> phone(String phone, Object score, Object heardAs) {
        var m = new HashMap<String, Object>();
        m.put("phone", phone);
        m.put("score", score);
        m.put("heardAs", heardAs);
        return m;
    }

    private static Map<String, Object> entry(long q, Object answer) {
        var m = new HashMap<String, Object>();
        m.put("questionId", q);
        m.put("answer", answer);
        return m;
    }

    private BigDecimal credit(long attempt, long q) {
        return jdbc.queryForObject("select credit from student_answers where attempt_id = ? and question_id = ?", BigDecimal.class, attempt, q);
    }

    private long start(Account u, long bank) throws Exception {
        return idOf(postJson("/api/banks/" + bank + "/attempts", u, Map.of()).andExpect(status().isCreated()), "id");
    }

    private ResultActions check(Account u, long attempt, long q, Object answer) throws Exception {
        return postJson("/api/attempts/" + attempt + "/questions/" + q + "/check", u, Map.of("answer", answer));
    }

    // ---- ranh giới tin cậy: máy chủ chỉ nhận kết quả khớp câu ----

    @Test
    void forgedOrMalformedAnswersAreWrongAndNeverAServerError() throws Exception {
        var admin = admin();
        long bank = bank(true);
        List<Object> answers = new ArrayList<>();
        answers.add(Map.of("score", "85", "phones", List.of(phone("K", 85, null), phone("AE", 85, null), phone("T", 85, null)))); // điểm là chuỗi
        answers.add(Map.of("score", 85.0, "phones", List.of(phone("K", 85, null), phone("AE", 85, null), phone("T", 85, null)))); // số thực
        answers.add(Map.of("score", 101, "phones", List.of(phone("K", 101, null), phone("AE", 101, null), phone("T", 101, null)))); // ngoài 0..100
        answers.add(Map.of("score", 90, "phones", Map.of("K", 90))); // phones không phải mảng
        answers.add(Map.of("score", 90, "phones", List.of(phone("T", 90, null), phone("AE", 90, null), phone("K", 90, null)))); // sai thứ tự
        answers.add(Map.of("score", 90, "phones", List.of(phone("K", 90, null), phone("AE", 90, "XX"), phone("T", 90, null)))); // heardAs lạ
        answers.add(Map.of("score", 90, "phones", List.of(phone("K", 90, null), phone("AE", 90, 7), phone("T", 90, null)))); // heardAs là số
        answers.add(Map.of("score", 90, "phones", List.of(phone("K", 90, null), phone("AE", 90, null)))); // thiếu âm
        answers.add(Map.of("score", 90, "phones", List.of(phone("K", 90, null), phone("AE", 90, null), phone("T", 90, null), phone("S", 90, null)))); // thừa âm
        answers.add("90"); // không phải object
        answers.add(List.of(90)); // mảng
        answers.add(Map.of("score", 90)); // thiếu phones
        answers.add(Map.of("score", 90, "phones", List.of(Map.of("phone", "K"), phone("AE", 90, null), phone("T", 90, null)))); // âm thiếu điểm
        answers.add(Map.of("score", 90, "phones", List.of(phone("k", 90, null), phone("ae", 90, null), phone("t", 90, null)))); // tên âm viết thường
        answers.add(catAnswer(90, 100, 100, 100)); // điểm cả từ lệch trung bình (100) quá 1
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            ids.add(word(admin, bank, "cat"));
        }
        long ok = word(admin, bank, "cat");
        long empty = word(admin, bank, "cat");

        var u = student(0);
        long attempt = start(u, bank);
        List<Map<String, Object>> sent = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            sent.add(entry(ids.get(i), answers.get(i)));
        }
        sent.add(entry(ok, Map.of("score", 90, "phones", List.of(phone("K", 89, null), phone("AE", 90, "EH"), phone("T", 91, null)))));
        sent.add(entry(empty, null));
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", sent)).andExpect(status().isOk())
                .andExpect(jsonPath("$.maxScore").value(answers.size() + 2));

        for (int i = 0; i < answers.size(); i++) {
            assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, ids.get(i))), "trường hợp " + i + ": " + answers.get(i));
        }
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, ok)), "heardAs thuộc 39 âm, điểm khớp trung bình: đúng");
    }

    @Test
    void thresholdAndMeanToleranceBoundaries() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long at80 = word(admin, bank, "cat");
        long at79 = word(admin, bank, "cat");
        long offByOne = word(admin, bank, "cat");
        long offByTwo = word(admin, bank, "cat");
        var u = student(0);
        long attempt = start(u, bank);
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                entry(at80, catAnswer(80, 80, 80, 80)),
                entry(at79, catAnswer(79, 79, 79, 79)),
                entry(offByOne, catAnswer(80, 81, 81, 81)),   // trung bình 81, lệch đúng 1: vẫn nhận
                entry(offByTwo, catAnswer(80, 82, 82, 82))))) // lệch 2: không nhận
                .andExpect(status().isOk());
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, at80)), "đúng ngưỡng 80 là đạt");
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, at79)));
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, offByOne)));
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, offByTwo)));
    }

    // ---- kiểm tra từng câu (D-150) ----

    @Test
    void checkUsesTheServerThresholdAndRevealsTargetPhonesOnlyWhenLockedWrong() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long good = word(admin, bank, "cat");
        long bad = word(admin, bank, "cat");
        var u = student(0);
        long attempt = start(u, bank);

        check(u, attempt, good, catAnswer(85, 85, 85, 85)).andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.correctAnswer").doesNotExist());

        check(u, attempt, bad, catAnswer(100, 10, 10, 10)).andExpect(status().isOk()) // điểm tự sửa lên 100
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.correctAnswer").doesNotExist());
        check(u, attempt, bad, catAnswer(60, 60, 60, 60)).andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.correctAnswer").doesNotExist());
        check(u, attempt, bad, catAnswer(70, 70, 70, 70)).andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.checksLeft").value(0))
                .andExpect(jsonPath("$.correctAnswer.phones").value(CAT));
        check(u, attempt, bad, catAnswer(95, 95, 95, 95)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("retry_exhausted"));
        // check sai định dạng: 400, không tính lượt
        check(u, attempt, good, "95").andExpect(status().isBadRequest());

        // nộp bài: câu đã khóa giữ câu trả lời của lần kiểm tra cuối, gửi điểm khác lúc nộp không có tác dụng
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(
                entry(good, catAnswer(10, 10, 10, 10)),
                entry(bad, catAnswer(95, 95, 95, 95))))).andExpect(status().isOk());
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, good)));
        assertEquals(0, BigDecimal.ZERO.compareTo(credit(attempt, bad)), "câu đã hết lượt thử không đổi thành đúng lúc nộp");
    }

    // ---- chỉ ở bộ luyện tập ----

    @Test
    void placementBankRejectsTheType() throws Exception {
        var admin = admin();
        long placement = insert("question_banks", Map.of("title", "Đầu vào", "status", "DRAFT", "mode", "EXAM", "purpose", "PLACEMENT",
                "time_limit_sec", 600));
        postJson(CMS + "/banks/" + placement + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "skill", "GRAMMAR",
                "payload", Map.of("word", "cat"))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.type").exists());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", placement));
    }

    @Test
    void changingAnExamBankQuestionToTheTypeIsRejected() throws Exception {
        var admin = admin();
        long exam = bank(true);
        jdbc.update("update question_banks set mode = 'EXAM' where id = ?", exam);
        long q = question(exam, "GAP_FILL", 1, "Điền", "{\"text\":\"I {1} home.\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"am\"]}}}");
        patch(CMS + "/questions/" + q, admin, Map.of("type", "PRONOUNCE_WORD", "payload", Map.of("word", "cat"), "answerKey", Map.of()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.type").exists());
        assertEquals("GAP_FILL", jdbc.queryForObject("select type from questions where id = ?", String.class, q));
    }

    @Test
    void practiceSetHoldingTheTypeCannotSwitchToExamMode() throws Exception {
        var admin = admin();
        long course = insert("courses", Map.of("slug", "pw-" + UUID.randomUUID(), "title", "Khóa " + UUID.randomUUID(), "status", "PUBLISHED"));
        long set = idOf(postJson(CMS + "/practice-sets", admin, Map.of("title", "Đề " + UUID.randomUUID(), "skill", "GRAMMAR",
                "courseIds", List.of(course))).andExpect(status().isCreated()), "id");
        word(admin, set, "cat");
        patch(CMS + "/practice-sets/" + set, admin, Map.of("mode", "EXAM"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.mode").exists());
        assertEquals("PRACTICE", jdbc.queryForObject("select mode from question_banks where id = ?", String.class, set));
        // bộ không còn câu loại này (đã xóa) thì chuyển được
        jdbc.update("delete from questions where bank_id = ?", set);
        patch(CMS + "/practice-sets/" + set, admin, Map.of("mode", "EXAM")).andExpect(status().isOk());
    }

    @Test
    void courseBankSwitchesToExamOnlyWithoutTheType() throws Exception {
        var admin = admin();
        long bank = bank(true);
        question(bank, "TRUE_FALSE", 1, "Trời xanh", "{}", "{\"value\":\"TRUE\"}");
        jdbc.update("update questions set variant = 'TF' where bank_id = ?", bank);
        patch(CMS + "/banks/" + bank, admin, Map.of("mode", "EXAM")).andExpect(status().isOk());
        patch(CMS + "/banks/" + bank, admin, Map.of("mode", "PRACTICE")).andExpect(status().isOk());
        long q = word(admin, bank, "cat");
        patch(CMS + "/banks/" + bank, admin, Map.of("mode", "PRACTICE")).andExpect(status().isOk()); // giữ PRACTICE luôn được
        patch(CMS + "/banks/" + bank, admin, Map.of("mode", "EXAM")).andExpect(status().isBadRequest());
        assertEquals("PRACTICE", jdbc.queryForObject("select mode from question_banks where id = ?", String.class, bank));
        assertEquals(1, count("select count(*) from questions where id = ?", q));
    }

    // ---- sửa câu: tra lại chuỗi âm, không chấm lại ----

    @Test
    void editingTheWordRelooksPhonesBumpsVersionButNeverRegrades() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long q = word(admin, bank, "cat");
        var u = student(0);
        long attempt = start(u, bank);
        postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", List.of(entry(q, catAnswer(90, 90, 90, 90)))))
                .andExpect(status().isOk());

        // web bỏ phones khi đổi từ: máy chủ tra lại CMUdict
        JsonNode edited = body(patch(CMS + "/questions/" + q, admin, Map.of("payload", Map.of("word", "dog"))).andExpect(status().isOk()));
        assertEquals("D AO G", edited.at("/payload/phones").asText(), edited::toString);
        assertEquals(2, edited.get("answerVersion").asInt(), "đổi chuỗi âm là đổi cách chấm");
        assertEquals(false, edited.get("regradeRequired").asBoolean(), "dạng này không chấm lại");
        postJson("/api/admin/questions/" + q + "/regrade", admin, Map.of("answerVersion", 2)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("not_regradable"));
        assertEquals(0, BigDecimal.ONE.compareTo(credit(attempt, q)), "bài cũ giữ nguyên điểm");

        // gửi lại đúng payload đang lưu: không tăng phiên bản
        JsonNode same = body(patch(CMS + "/questions/" + q, admin, Map.of("payload", Map.of("word", "dog", "phones", "D AO G")))
                .andExpect(status().isOk()));
        assertEquals(2, same.get("answerVersion").asInt());

        // từ mới không có trong CMUdict và không có phones: 400, câu giữ nguyên
        patch(CMS + "/questions/" + q, admin, Map.of("payload", Map.of("word", "zzqxw"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['payload.phones']").exists());
        assertEquals("dog", jdbc.queryForObject("select payload->>'word' from questions where id = ?", String.class, q));
    }

    @Test
    void payloadSizeLimits() throws Exception {
        var admin = admin();
        long bank = bank(true);
        createWord(admin, bank, Map.of("word", "a".repeat(100), "phones", CAT)).andExpect(status().isCreated());
        createWord(admin, bank, Map.of("word", "a".repeat(101), "phones", CAT)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['payload.word']").exists());
        String sixty = String.join(" ", java.util.Collections.nCopies(60, "AH"));
        createWord(admin, bank, Map.of("word", "long", "phones", sixty)).andExpect(status().isCreated());
        createWord(admin, bank, Map.of("word", "long", "phones", sixty + " AH")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details['payload.phones']").exists());
        createWord(admin, bank, Map.of("word", "cat", "phones", CAT, "audio", "x")).andExpect(status().isBadRequest()); // trường lạ
        createWord(admin, bank, Map.of("word", 5)).andExpect(status().isBadRequest());
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "payload", Map.of("word", "cat"),
                "variant", "TF")).andExpect(status().isBadRequest());
        postJson(CMS + "/banks/" + bank + "/questions", admin, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "payload", Map.of("word", "cat"),
                "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", true)))).andExpect(status().isBadRequest());
    }

    // ---- phân quyền ----

    @Test
    void learnersCannotAuthorAndCannotTouchAnotherLearnersAttempt() throws Exception {
        var admin = admin();
        long bank = bank(true);
        long q = word(admin, bank, "cat");
        var owner = student(0);
        var other = student(0);

        createWord(other, bank, Map.of("word", "cat")).andExpect(status().isForbidden());
        patch(CMS + "/questions/" + q, other, Map.of("payload", Map.of("word", "dog"))).andExpect(status().isForbidden());
        patch(CMS + "/banks/" + bank, other, Map.of("mode", "EXAM")).andExpect(status().isForbidden());
        mvcUnauthenticatedCreate(bank);

        long attempt = start(owner, bank);
        check(other, attempt, q, catAnswer(90, 90, 90, 90)).andExpect(status().isNotFound());
        postJson("/api/attempts/" + attempt + "/submit", other, Map.of("answers", List.of(entry(q, catAnswer(90, 90, 90, 90)))))
                .andExpect(status().isNotFound());
        assertEquals(0, count("select count(*) from attempt_question_checks where attempt_id = ?", attempt));
        assertEquals("cat", jdbc.queryForObject("select payload->>'word' from questions where id = ?", String.class, q));
    }

    private void mvcUnauthenticatedCreate(long bank) throws Exception {
        postJson(CMS + "/banks/" + bank + "/questions", null, Map.of("type", "PRONOUNCE_WORD", "prompt", "p", "payload", Map.of("word", "cat")))
                .andExpect(status().isUnauthorized());
    }
}
