package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** FR-ADM-02 (không gồm import): CMS bộ câu hỏi và câu hỏi, kiểm tra theo dạng, khóa khi đã có bài nộp, xóa an toàn. */
class CmsQuestionTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";

    private static MockHttpServletRequestBuilder post(String url) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return a == null ? mvc.perform(req) : send(req, a.accessToken());
    }

    private long idOf(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    /** Topic học thử đã PUBLISHED trọn chuỗi để học viên thấy bộ câu hỏi sau khi xuất bản; kèm một bài học cùng topic. */
    private record Place(long topic, long lesson, long otherTopicLesson) {}

    private Place place() {
        long c = insert("courses", Map.of("slug", "q-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        long t2 = insert("topics", Map.of("level_id", lv, "title", "T2", "is_free_trial", true, "status", "PUBLISHED"));
        return new Place(t, lesson(t), lesson(t2));
    }

    private long lesson(long topic) {
        return insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "B", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "dQw4w9WgXcQ", "duration_sec", 60));
    }

    private long bank(Account a, long topic) throws Exception {
        return idOf(call(post(CMS + "/topics/" + topic + "/banks"), a, Map.of("title", "Bộ", "isTrial", false)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT")));
    }

    private ResultActions question(Account a, long bank, Map<String, Object> body) throws Exception {
        return call(post(CMS + "/banks/" + bank + "/questions"), a, body);
    }

    private static Map<String, Object> q(String type, Map<String, Object> rest) {
        var m = new java.util.HashMap<String, Object>(rest);
        m.put("type", type);
        m.putIfAbsent("prompt", "Đề " + type);
        return m;
    }

    private static Map<String, Object> mcq() {
        return q("CHOICE_ONE", Map.of("choices", List.of(Map.of("label", "A", "content", "Therefore", "isCorrect", false),
                Map.of("label", "B", "content", "Nevertheless", "isCorrect", true, "explanation", "Đối lập"))));
    }

    private static Map<String, Object> cloze() {
        return q("GAP_FILL", Map.of("payload", gapsPayload("I like {b1} and {b2}.", "b1", "b2"),
                "answerKey", gapsKey(Map.of("b1", List.of("tea", "Tea"), "b2", List.of("SECRETCLOZE")))));
    }

    private static Map<String, Object> gapsPayload(String text, String... ids) {
        return Map.of("text", text, "gaps", java.util.Arrays.stream(ids).map(i -> Map.of("id", i, "mode", "TYPE")).toList());
    }

    private static Map<String, Object> gapsKey(Map<String, List<String>> accepted) {
        var gaps = new java.util.LinkedHashMap<String, Object>();
        accepted.forEach((id, a) -> gaps.put(id, Map.of("accepted", a)));
        return Map.of("gaps", gaps);
    }

    private static final String REVERSED = "by workers was built The bridge";

    private static Map<String, Object> build() {
        return q("ORDER", Map.of("payload", Map.of("units", List.of(Map.of("id", "b2", "text", "was built"),
                Map.of("id", "b1", "text", "The bridge"), Map.of("id", "b3", "text", "by workers")), "join", "SPACE"),
                "answerKey", Map.of("accepted", List.of("The bridge was built by workers"))));
    }

    // ---- quyền ----

    @Test
    void onlyAdminAndEditorMayUseTheQuestionCms() throws Exception {
        var place = place();
        var admin = withRole("ADMIN");
        var editor = withRole("EDITOR");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place.topic);
        call(get(CMS + "/banks/" + bank), null, null).andExpect(status().isUnauthorized());
        call(get(CMS + "/banks/" + bank), student, null).andExpect(status().isForbidden());
        call(post(CMS + "/topics/" + place.topic + "/banks"), student, Map.of("title", "x")).andExpect(status().isForbidden());
        call(get(CMS + "/grammar-elements"), student, null).andExpect(status().isForbidden());
        call(get(CMS + "/banks/" + bank), editor, null).andExpect(status().isOk());
        call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk());
        bank(editor, place.topic);
    }

    @Test
    void grammarElementsAreTheEightBuiltInOnesAndTagsAreChecked() throws Exception {
        var admin = withRole("EDITOR");
        call(get(CMS + "/grammar-elements"), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[*].code", hasItems("RELATIVE_CLAUSE", "PASSIVE", "OTHER_COMMON")));
        long bank = bank(admin, place().topic);
        var body = mcq();
        body.put("grammarElementCodes", List.of("PASSIVE", "RELATIVE_CLAUSE"));
        question(admin, bank, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.grammarElementCodes[0]").value("RELATIVE_CLAUSE")).andExpect(jsonPath("$.grammarElementCodes[1]").value("PASSIVE"));
        var bad = mcq();
        bad.put("grammarElementCodes", List.of("PASSIVE", "NOPE"));
        question(admin, bank, bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details['grammarElementCodes']").exists());
    }

    // ---- bộ câu hỏi ----

    @Test
    void bankLifecycleWithLessonCheckListingAndPublishRules() throws Exception {
        var admin = withRole("ADMIN");
        var place = place();
        call(get(CMS + "/topics/999999999/banks"), admin, null).andExpect(status().isNotFound());
        call(post(CMS + "/topics/" + place.topic + "/banks"), admin, Map.of("title", "x", "lessonId", place.otherTopicLesson))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.lessonId").exists());
        call(post(CMS + "/topics/" + place.topic + "/banks"), admin, Map.of("title", "x", "lessonId", 999999999L)).andExpect(status().isBadRequest());
        call(post(CMS + "/topics/" + place.topic + "/banks"), admin, Map.of("title", " ")).andExpect(status().isBadRequest());

        long bank = idOf(call(post(CMS + "/topics/" + place.topic + "/banks"), admin, Map.of("title", "Bộ A", "lessonId", place.lesson, "isTrial", true))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.lessonId").value(place.lesson)).andExpect(jsonPath("$.isTrial").value(true)));
        call(patch(CMS + "/banks/" + bank), admin, Map.of("lessonId", place.otherTopicLesson)).andExpect(status().isBadRequest());
        call(patch(CMS + "/banks/" + bank), admin, Map.of("title", "Bộ B", "isTrial", false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Bộ B")).andExpect(jsonPath("$.isTrial").value(false)).andExpect(jsonPath("$.lessonId").value(place.lesson))
                .andExpect(jsonPath("$.topicId").value(place.topic));
        call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.topicLessons[0].id").value(place.lesson));
        call(patch(CMS + "/banks/" + bank), admin, Map.of("clearLesson", true, "lessonId", place.lesson)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.lessonId").exists());
        call(patch(CMS + "/banks/" + bank), admin, Map.of("clearLesson", true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").isEmpty());
        call(patch(CMS + "/banks/" + bank), admin, Map.of("lessonId", place.lesson)).andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(place.lesson));
        call(get(CMS + "/topics/" + place.topic + "/banks"), admin, null).andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].questionCount").value(0));

        // xuất bản bộ rỗng: 400; có câu rồi thì được và idempotent
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.questions").exists());
        question(admin, bank, mcq()).andExpect(status().isCreated());
        for (int i = 0; i < 2; i++) {
            call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"))
                    .andExpect(jsonPath("$.questionCount").value(1));
        }
        for (int i = 0; i < 2; i++) {
            call(post(CMS + "/banks/" + bank + "/unpublish"), admin, null).andExpect(jsonPath("$.status").value("DRAFT"));
        }
        call(get(CMS + "/banks/999999999"), admin, null).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
        long scratch = bank(admin, place.topic); // bộ còn câu nhưng chưa ai làm: xóa cả bộ
        question(admin, scratch, mcq()).andExpect(status().isCreated());
        call(delete(CMS + "/banks/" + scratch), admin, null).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", scratch));
    }

    // ---- câu hỏi: mỗi dạng một ca hợp lệ ----

    @Test
    void everySupportedTypeAcceptsAValidQuestionAndStoresItExactly() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(admin, place().topic);
        var cases = List.of(mcq(), cloze(), build(),
                q("MATCH", Map.of("payload", Map.of("items", List.of(Map.of("id", "l1", "text", "It rained"), Map.of("id", "l2", "text", "He studied")),
                        "options", List.of(Map.of("id", "r1", "text", "so we stayed"), Map.of("id", "r2", "text", "because he wanted"))),
                        "answerKey", Map.of("matches", Map.of("l1", "r1", "l2", "r2")))),
                q("REWRITE", Map.of("payload", Map.of("sentence", "It was hard. We won.", "requiredWord", "although"),
                        "answerKey", Map.of("accepted", List.of("Although it was hard, we won.")))),
                q("REWRITE", Map.of("payload", Map.of("sentence", "It was hard. We won.", "requiredWord", "although"))), // không có key: Cam chấm
                q("PICK_IN_TEXT", Map.of("payload", Map.of("tokens", List.of("The", "book", "that", "I", "read", "was", "good")),
                        "answerKey", Map.of("spans", List.of(Map.of("start", 2, "end", 4, "element", "RELATIVE_CLAUSE"))))),
                q("FIX_ERROR", Map.of("payload", Map.of("tokens", List.of("The", "letter", "was", "write")),
                        "answerKey", Map.of("position", 3, "corrections", List.of("written")))),
                q("REWRITE", Map.of("payload", Map.of("sentence", "They built it.", "requiredElement", "PASSIVE"))),
                q("WRITING", Map.of("payload", Map.of("task", "Do you agree?", "requiredWords", 120))),
                q("SPEAKING", Map.of("payload", Map.of("part", 1, "prompt", "Do you work or study?"))),
                q("SPEAKING", Map.of("payload", Map.of("part", 2, "prompt", "Describe a trip.", "cueCard", List.of("where", "when"), "maxSeconds", 120))));
        for (var body : cases) {
            ResultActions r = question(admin, bank, body).andExpect(status().isCreated()).andExpect(jsonPath("$.type").value(body.get("type")));
            JsonNode saved = json.readTree(r.andReturn().getResponse().getContentAsString());
            if (body.get("payload") != null) {
                var expected = json.valueToTree(body.get("payload"));
                if ("ORDER".equals(body.get("type"))) {
                    // D-202: server sinh lại id khối (không lộ thứ tự đúng); chữ và kiểu xếp giữ nguyên
                    expected.get("units").forEach(u -> ((com.fasterxml.jackson.databind.node.ObjectNode) u).remove("id"));
                    var got = saved.get("payload").deepCopy();
                    got.get("units").forEach(u -> ((com.fasterxml.jackson.databind.node.ObjectNode) u).remove("id"));
                    assertEquals(expected, got, "ORDER");
                } else {
                    assertEquals(expected, saved.get("payload"), String.valueOf(body.get("type")));
                }
            }
            if (body.get("answerKey") != null) {
                assertEquals(json.valueToTree(body.get("answerKey")), saved.get("answerKey"), String.valueOf(body.get("type")));
            }
        }
        call(get(CMS + "/banks/" + bank), admin, null).andExpect(jsonPath("$.questions", hasSize(cases.size())))
                .andExpect(jsonPath("$.questions[0].choices[?(@.isCorrect==true)].label").value(hasItems("B")))
                .andExpect(jsonPath("$.questions[0].choices", hasSize(2)));
    }

    // ---- câu hỏi: các ca sai chính ----

    private void rejected(Account a, long bank, Map<String, Object> body, String detailField) throws Exception {
        question(a, bank, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("validation_failed"))
                .andExpect(jsonPath("$.error.details['" + detailField + "']").exists());
    }

    @Test
    void invalidQuestionsAreRejectedWithTheOffendingField() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(admin, place().topic);
        var ok = Map.of("label", "A", "content", "x", "isCorrect", true);
        var no = Map.of("label", "B", "content", "y", "isCorrect", false);

        // trắc nghiệm
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(ok))), "choices");
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(no, Map.of("label", "C", "content", "z", "isCorrect", false)))), "choices");
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(ok, Map.of("label", "B", "content", "z", "isCorrect", true)))), "choices");
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(ok, Map.of("label", "A", "content", "z", "isCorrect", false)))), "choices[1].label");
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(ok, no), "payload", Map.of("x", 1))), "payload");
        rejected(admin, bank, q("CHOICE_ONE", Map.of("choices", List.of(ok, no), "answerKey", Map.of("choiceId", 1))), "answerKey");
        // ghép cặp
        var side = Map.of("items", List.of(Map.of("id", "l1", "text", "a"), Map.of("id", "l2", "text", "b")),
                "options", List.of(Map.of("id", "r1", "text", "c"), Map.of("id", "r2", "text", "d")));
        rejected(admin, bank, q("MATCH", Map.of("payload", side, "answerKey", Map.of("matches", Map.of("l1", "r1")))), "answerKey.matches");
        rejected(admin, bank, q("MATCH", Map.of("payload", side, "answerKey", Map.of("matches", Map.of("l1", "r1", "l2", "r9")))), "answerKey.matches.l2");
        // điền từ
        var clozePayload = gapsPayload("A {b1} B {b2}", "b1", "b2");
        rejected(admin, bank, q("GAP_FILL", Map.of("payload", gapsPayload("A {b1} B {b3}", "b1", "b2"),
                "answerKey", gapsKey(Map.of("b1", List.of("x"), "b2", List.of("y"))))), "payload.text");
        rejected(admin, bank, q("GAP_FILL", Map.of("payload", clozePayload, "answerKey", gapsKey(Map.of("b1", List.of("x"))))), "answerKey.gaps");
        rejected(admin, bank, q("GAP_FILL", Map.of("payload", clozePayload, "answerKey", gapsKey(Map.of("b1", List.of("x"), "b2", List.of())))),
                "answerKey.gaps.b2.accepted");
        // viết lại
        rejected(admin, bank, q("REWRITE", Map.of("payload", Map.of("sentence", "s"))), "payload");
        rejected(admin, bank, q("REWRITE", Map.of("payload", Map.of("sentence", "s", "requiredWord", "w"), "answerKey", Map.of("accepted", "x"))),
                "answerKey.accepted");
        rejected(admin, bank, q("REWRITE", Map.of("payload", Map.of("sentence", "s", "requiredWord", "w"), "answerKey", Map.of("acceptedAnswers", List.of("x")))),
                "answerKey.acceptedAnswers"); // tên khóa cũ
        rejected(admin, bank, q("REWRITE", Map.of("payload", Map.of("sentence", "s", "requiredElement", "NOPE"))), "payload.requiredElement");
        // nhận diện, sửa lỗi
        var tokens = Map.of("tokens", List.of("a", "b", "c"));
        rejected(admin, bank, q("PICK_IN_TEXT", Map.of("payload", tokens, "answerKey", Map.of("spans", List.of(Map.of("start", 1, "end", 3, "element", "PASSIVE"))))),
                "answerKey.spans[0]");
        rejected(admin, bank, q("PICK_IN_TEXT", Map.of("payload", tokens, "answerKey", Map.of("spans", List.of(Map.of("start", 0, "end", 1, "element", "NOPE"))))),
                "answerKey.spans[0].element");
        rejected(admin, bank, q("FIX_ERROR", Map.of("payload", tokens, "answerKey", Map.of("position", 3, "corrections", List.of("x")))), "answerKey.position");
        rejected(admin, bank, q("FIX_ERROR", Map.of("payload", tokens, "answerKey", Map.of("position", 1, "corrections", List.of()))), "answerKey.corrections");
        // sắp xếp
        var units = Map.of("units", List.of(Map.of("id", "b1", "text", "a"), Map.of("id", "b2", "text", "b"), Map.of("id", "b3", "text", "c")), "join", "SPACE");
        rejected(admin, bank, q("ORDER", Map.of("payload", units, "answerKey", Map.of("accepted", List.of("a b")))), "answerKey.accepted[0]");
        rejected(admin, bank, q("ORDER", Map.of("payload", units, "answerKey", Map.of("accepted", List.of("a b c", "a b b")))), "answerKey.accepted[1]");
        rejected(admin, bank, q("ORDER", Map.of("payload", units, "answerKey", Map.of("order", List.of("b1", "b2", "b3")))), "answerKey.order"); // khóa cũ
        // viết, nói, dạng lạ, choices ở dạng khác
        rejected(admin, bank, q("WRITING", Map.of("payload", Map.of("task", "t", "requiredWords", 0))), "payload.requiredWords");
        rejected(admin, bank, q("WRITING", Map.of("payload", Map.of("task", "t", "requiredWords", 50), "answerKey", Map.of("x", 1))), "answerKey");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("x", 1))), "payload.x");
        // nói: part, prompt, cueCard chỉ part 2, maxSeconds 10..180, không answerKey
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 4, "prompt", "p"))), "payload.part");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 1))), "payload.prompt");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 1, "prompt", "x".repeat(2001)))), "payload.prompt");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 1, "prompt", "p", "cueCard", List.of("a")))), "payload.cueCard");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 2, "prompt", "p", "maxSeconds", 9))), "payload.maxSeconds");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 2, "prompt", "p", "maxSeconds", 181))), "payload.maxSeconds");
        rejected(admin, bank, q("SPEAKING", Map.of("payload", Map.of("part", 2, "prompt", "p"), "answerKey", Map.of("x", 1))), "answerKey");
        rejected(admin, bank, q("NOPE", Map.of()), "type");
        rejected(admin, bank, q("WRITING", Map.of("payload", Map.of("task", "t", "requiredWords", 50), "choices", List.of(ok, no))), "choices");
        question(admin, bank, Map.of("type", "CHOICE_ONE")).andExpect(status().isBadRequest()); // thiếu prompt
        question(admin, 999999999L, mcq()).andExpect(status().isNotFound());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    @Test
    void payloadMayOnlyHoldTheFieldsOfItsTypeSoNoAnswerCanLeakToStudents() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(admin, place().topic);
        var tokens = List.of("a", "b", "c");
        for (String leak : new String[] {"answerKey", "answer", "solution", "correct", "order", "spans"}) {
            rejected(admin, bank, q("FIX_ERROR", Map.of("payload", Map.of("tokens", tokens, leak, "x"),
                    "answerKey", Map.of("position", 1, "corrections", List.of("x")))), "payload." + leak);
            rejected(admin, bank, q("WRITING", Map.of("payload", Map.of("task", "t", "requiredWords", 10, leak, "x"))), "payload." + leak);
            var leaky = new java.util.HashMap<>(gapsPayload("{b}", "b"));
            leaky.put(leak, "x");
            rejected(admin, bank, q("GAP_FILL", Map.of("payload", leaky, "answerKey", gapsKey(Map.of("b", List.of("x"))))), "payload." + leak);
        }
        // sửa payload bằng PATCH cũng bị chặn như vậy
        long id = idOf(question(admin, bank, cloze()).andExpect(status().isCreated()));
        call(patch(CMS + "/questions/" + id), admin, Map.of("payload", Map.of("text", "I like {b1} and {b2}.", "gaps", List.of(Map.of("id", "b1", "mode", "TYPE"), Map.of("id", "b2", "mode", "TYPE")), "answers", "x")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details['payload.answers']").exists());
    }

    // ---- dữ liệu CMS khớp grader: học viên làm và chấm đúng ----

    @Test
    void questionsMadeInTheCmsAreGradedCorrectlyAndNeverLeakAnswersToStudents() throws Exception {
        var admin = withRole("EDITOR");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place().topic);
        long mcqId = idOf(question(admin, bank, mcq()));
        long clozeId = idOf(question(admin, bank, cloze()));
        long buildId = idOf(question(admin, bank, build()));
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());

        // đề của học viên: không answerKey, không isCorrect, không đáp án, không giải thích
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.questions", hasSize(3)))
                .andExpect(content().string(not(containsString("answerKey")))).andExpect(content().string(not(containsString("isCorrect"))))
                .andExpect(content().string(not(containsString("SECRETCLOZE")))).andExpect(content().string(not(containsString("Đối lập"))));

        JsonNode detail = json.readTree(call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[1].answerKey.gaps.b2.accepted[0]").value("SECRETCLOZE")).andReturn().getResponse().getContentAsString());
        long right = 0;
        for (JsonNode c : detail.at("/questions/0/choices")) {
            if (c.get("isCorrect").asBoolean()) {
                right = c.get("id").asLong();
            }
        }
        var idOfUnit = new java.util.HashMap<String, String>();
        detail.at("/questions/2/payload/units").forEach(u -> idOfUnit.put(u.get("text").asText(), u.get("id").asText()));
        var correctOrder = List.of(idOfUnit.get("The bridge"), idOfUnit.get("was built"), idOfUnit.get("by workers"));
        long attempt = idOf(call(post("/api/banks/" + bank + "/attempts"), student, null).andExpect(status().isCreated()));
        call(post("/api/attempts/" + attempt + "/submit"), student, Map.of("answers", List.of(
                Map.of("questionId", mcqId, "answer", Map.of("choiceId", right)),
                Map.of("questionId", clozeId, "answer", Map.of("gaps", Map.of("b1", "  TEA ", "b2", "secretcloze"))),
                Map.of("questionId", buildId, "answer", Map.of("order", correctOrder)))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score").value(3)).andExpect(jsonPath("$.maxScore").value(3));

        // bộ chưa xuất bản thì học viên không thấy
        call(post(CMS + "/banks/" + bank + "/unpublish"), admin, null).andExpect(status().isOk());
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isNotFound());
    }

    @Test
    void publishedBankBecomesVisibleToStudents() throws Exception {
        var admin = withRole("ADMIN");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place().topic);
        question(admin, bank, mcq()).andExpect(status().isCreated());
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isNotFound());
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isOk());
    }

    // ---- khóa khi đã có bài nộp ----

    @Test
    void onceSubmittedAnswersAreEditableButTypeAndExistingChoicesStayLocked() throws Exception {
        var admin = withRole("ADMIN");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place().topic);
        long mcqId = idOf(question(admin, bank, mcq()));
        long buildId = idOf(question(admin, bank, build()));
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        long attempt = idOf(call(post("/api/banks/" + bank + "/attempts"), student, null).andExpect(status().isCreated()));
        call(post("/api/attempts/" + attempt + "/submit"), student, Map.of("answers", List.of())).andExpect(status().isOk());

        // ĐÃ SỬA theo chấm lại bài cũ: sửa đáp án khi có bài nộp là 200 và tăng answerVersion (trước đây là 409 has_submissions);
        // chỉ đổi dạng câu hỏi và bỏ lựa chọn đang có mới còn bị 409
        call(patch(CMS + "/questions/" + buildId), admin, Map.of("answerKey", Map.of("accepted", List.of(REVERSED)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.answerVersion").value(2)).andExpect(jsonPath("$.regradeRequired").value(true));
        call(patch(CMS + "/questions/" + buildId), admin, Map.of("type", "WRITING", "payload", Map.of("task", "t", "requiredWords", 5), "answerKey", json.nullNode()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("has_submissions"));
        call(patch(CMS + "/questions/" + mcqId), admin, Map.of("choices", List.of(Map.of("label", "A", "content", "Therefore", "isCorrect", true),
                Map.of("label", "C", "content", "Besides", "isCorrect", false)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("has_submissions")); // bỏ nhãn B

        // gửi lại đúng dữ liệu cũ: không tính là đổi, không tăng phiên bản
        call(patch(CMS + "/questions/" + buildId), admin, Map.of("answerKey", Map.of("accepted", List.of(REVERSED)), "payload", build().get("payload")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answerVersion").value(2));
        call(patch(CMS + "/questions/" + mcqId), admin, Map.of("choices", List.of(Map.of("label", "B", "content", "Nevertheless", "isCorrect", true,
                "explanation", "Đối lập"), Map.of("label", "A", "content", "Therefore", "isCorrect", false)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.answerVersion").value(1));

        // prompt, giải thích, thứ tự, thẻ vẫn sửa được
        call(patch(CMS + "/questions/" + buildId), admin, Map.of("prompt", "Đề mới", "explanation", "Giải thích mới", "sortOrder", 9,
                "grammarElementCodes", List.of("PASSIVE"))).andExpect(status().isOk()).andExpect(jsonPath("$.prompt").value("Đề mới"))
                .andExpect(jsonPath("$.sortOrder").value(9)).andExpect(jsonPath("$.grammarElementCodes[0]").value("PASSIVE"))
                .andExpect(jsonPath("$.answerKey.accepted[0]").value(REVERSED)).andExpect(jsonPath("$.answerVersion").value(2));
        call(patch(CMS + "/questions/" + buildId), admin, Map.of("grammarElementCodes", List.of())).andExpect(jsonPath("$.grammarElementCodes", hasSize(0)));
        assertEquals("Đề mới", jdbc.queryForObject("select prompt from questions where id = ?", String.class, buildId));
    }

    @Test
    void patchBeforeAnySubmissionAppliesTheNewContentAndRevalidates() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(admin, place().topic);
        long mcqId = idOf(question(admin, bank, mcq()));
        call(patch(CMS + "/questions/" + mcqId), admin, Map.of("choices", List.of(Map.of("label", "A", "content", "x", "isCorrect", true),
                Map.of("label", "B", "content", "y", "isCorrect", false), Map.of("label", "C", "content", "z", "isCorrect", false))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.choices", hasSize(3)));
        assertEquals(3, count("select count(*) from question_choices where question_id = ?", mcqId));
        // PATCH dẫn tới trạng thái sai thì 400 và dữ liệu cũ còn nguyên
        call(patch(CMS + "/questions/" + mcqId), admin, Map.of("choices", List.of(Map.of("label", "A", "content", "x", "isCorrect", true)))).andExpect(status().isBadRequest());
        assertEquals(3, count("select count(*) from question_choices where question_id = ?", mcqId));
        // đổi dạng sang dạng không dùng choices phải xóa choices cùng lúc
        call(patch(CMS + "/questions/" + mcqId), admin, Map.of("type", "WRITING", "payload", Map.of("task", "t", "requiredWords", 5), "choices", List.of()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("WRITING")).andExpect(jsonPath("$.choices", hasSize(0)));
        assertEquals(0, count("select count(*) from question_choices where question_id = ?", mcqId));
        call(patch(CMS + "/questions/999999999"), admin, Map.of("prompt", "x")).andExpect(status().isNotFound());
    }

    // ---- xóa ----

    @Test
    void deletingQuestionsAndBanksIsSafe() throws Exception {
        var admin = withRole("ADMIN");
        var student = register(newEmail(), PASSWORD);
        var place = place();
        long bank = bank(admin, place.topic);
        var withTag = mcq();
        withTag.put("grammarElementCodes", List.of("PASSIVE"));
        long submitted = idOf(question(admin, bank, withTag));
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        long attempt = idOf(call(post("/api/banks/" + bank + "/attempts"), student, null).andExpect(status().isCreated()));
        long right = jdbc.queryForObject("select id from question_choices where question_id = ? and is_correct = true", Long.class, submitted);
        call(post("/api/attempts/" + attempt + "/submit"), student, Map.of("answers",
                List.of(Map.of("questionId", submitted, "answer", Map.of("choiceId", right))))).andExpect(status().isOk());

        long plain = idOf(question(admin, bank, withTag)); // thêm sau khi nộp nên chưa có bài trả lời
        // câu đã có bài nộp: 409 in_use và KHÔNG mất lựa chọn, thẻ (rollback trọn vẹn)
        call(delete(CMS + "/questions/" + submitted), admin, null).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("in_use"));
        assertEquals(2, count("select count(*) from question_choices where question_id = ?", submitted));
        assertEquals(1, count("select count(*) from question_grammar_tags where question_id = ?", submitted));
        call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$.questions", hasSize(2)));

        // câu chưa ai nộp: xóa luôn lựa chọn và thẻ
        call(delete(CMS + "/questions/" + plain), admin, null).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from question_choices where question_id = ?", plain));
        assertEquals(0, count("select count(*) from question_grammar_tags where question_id = ?", plain));
        call(delete(CMS + "/questions/" + plain), admin, null).andExpect(status().isNotFound());

        // bộ đã có lượt làm bài (kể cả bộ rỗng): 409 has_dependents, không mất câu nào
        call(delete(CMS + "/banks/" + bank), admin, null).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("has_dependents"));
        long emptyWithAttempt = bank(admin, place.topic);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id) values (?, ?)", student.id(), emptyWithAttempt);
        call(delete(CMS + "/banks/" + emptyWithAttempt), admin, null).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("has_dependents"));
        assertEquals(1, count("select count(*) from question_banks where id = ?", emptyWithAttempt));

        long empty = bank(admin, place.topic);
        call(delete(CMS + "/banks/" + empty), admin, null).andExpect(status().isNoContent());
        call(get(CMS + "/banks/" + empty), admin, null).andExpect(status().isNotFound());
    }

    @Test
    void bankDetailListsQuestionsBySortOrderWithAnswerKeysChoicesAndTags() throws Exception {
        var admin = withRole("ADMIN");
        long bank = bank(admin, place().topic);
        var second = build();
        second.put("sortOrder", 2);
        var first = mcq();
        first.put("sortOrder", 1);
        first.put("grammarElementCodes", List.of("INVERSION"));
        question(admin, bank, second).andExpect(status().isCreated());
        question(admin, bank, first).andExpect(status().isCreated());
        call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bank.questionCount").value(2)).andExpect(jsonPath("$.questions[0].type").value("CHOICE_ONE"))
                .andExpect(jsonPath("$.questions[0].grammarElementCodes[0]").value("INVERSION"))
                .andExpect(jsonPath("$.questions[0].choices[1].isCorrect").value(true))
                .andExpect(jsonPath("$.questions[1].type").value("ORDER")).andExpect(jsonPath("$.questions[1].answerKey.accepted", hasSize(1)));
    }

    // ---- D-69, D-70 ----

    @Test
    void studentsReadGrammarElementsInOrderWithEnglishNamesAndColors() throws Exception {
        var student = register(newEmail(), PASSWORD);
        mvc.perform(get("/api/grammar-elements")).andExpect(status().isUnauthorized());
        send(get("/api/grammar-elements"), student.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[0].code").value("RELATIVE_CLAUSE")).andExpect(jsonPath("$[0].name").value("Relative clause"))
                .andExpect(jsonPath("$[0].colorHex").value("#255a78")).andExpect(jsonPath("$[1].name").value("Inversion"))
                .andExpect(jsonPath("$[6].name").value("Seem / be likely / tend to")).andExpect(jsonPath("$[7].code").value("OTHER_COMMON"))
                .andExpect(jsonPath("$[0].id").doesNotExist());
    }

    @Test
    void instructionIsOptionalLimitedTo300AndReachesCmsAndStudents() throws Exception {
        var admin = withRole("ADMIN");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place().topic);
        var body = mcq();
        body.put("instruction", "  Chọn từ nối thích hợp.  ");
        long id = idOf(question(admin, bank, body).andExpect(status().isCreated()).andExpect(jsonPath("$.instruction").value("Chọn từ nối thích hợp.")));
        var tooLong = mcq();
        tooLong.put("instruction", "x".repeat(301));
        rejected(admin, bank, tooLong, "instruction");
        question(admin, bank, mcq()).andExpect(status().isCreated()).andExpect(jsonPath("$.instruction").doesNotExist());

        call(patch(CMS + "/questions/" + id), admin, Map.of("instruction", "Mới")).andExpect(status().isOk()).andExpect(jsonPath("$.instruction").value("Mới"));
        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].instruction").value("Mới")).andExpect(jsonPath("$.questions[1].instruction").doesNotExist());
        call(patch(CMS + "/questions/" + id), admin, Map.of("instruction", " ")).andExpect(status().isOk()).andExpect(jsonPath("$.instruction").doesNotExist());
    }

    @Test
    void gapLabelsAreOptionalButMustBeShortText() throws Exception {
        var admin = withRole("ADMIN");
        var student = register(newEmail(), PASSWORD);
        long bank = bank(admin, place().topic);
        var key = gapsKey(Map.of("b1", List.of("tea"), "b2", List.of("milk")));
        java.util.function.Function<Object, Map<String, Object>> withLabel = label -> q("GAP_FILL", Map.of(
                "payload", Map.of("text", "I like {b1} and {b2}.", "gaps", List.of(Map.of("id", "b1", "mode", "TYPE", "label", label),
                        Map.of("id", "b2", "mode", "TYPE"))), "answerKey", key));

        question(admin, bank, withLabel.apply("Đồ uống nóng")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.payload.gaps[0].label").value("Đồ uống nóng"));
        rejected(admin, bank, withLabel.apply(" "), "payload.gaps[0].label");
        rejected(admin, bank, withLabel.apply("x".repeat(101)), "payload.gaps[0].label");
        question(admin, bank, cloze()).andExpect(status().isCreated()); // không có label vẫn hợp lệ

        call(post(CMS + "/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        send(get("/api/banks/" + bank), student.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].payload.gaps[0].label").value("Đồ uống nóng"));
    }
}
