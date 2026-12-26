package com.pps.smartenglish.lessoncontent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-AI-05 (D-242): chuỗi âm của mục glossary tự tra từ điển espeak hoặc do Biên tập viên nhập, kiểm theo bộ token IPA. */
class GlossaryPhonesApiTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account editor() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'EDITOR'", u.id());
        return login(u.email(), PASSWORD);
    }

    private long lesson() {
        long c = insert("courses", Map.of("slug", "ph-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Topic", "is_free_trial", true, "status", "PUBLISHED"));
        return insert("lessons", Map.of("topic_id", t, "type", "VOCABULARY", "title", "Bài", "status", "PUBLISHED"));
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        return send(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), a.accessToken());
    }

    private ResultActions create(Account a, long lesson, String phrase, String phones) throws Exception {
        var body = new HashMap<String, Object>(Map.of("phrase", phrase, "meaningVi", "nghĩa", "source", "MANUAL"));
        if (phones != null) {
            body.put("phones", phones);
        }
        return call(MockMvcRequestBuilders.post(CMS + "/lessons/" + lesson + "/glossary"), a, body);
    }

    private long id(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private String stored(long id) {
        return jdbc.queryForObject("select phones from lesson_glossary where id = ?", String.class, id);
    }

    @Test
    void createFillsPhonesFromEspeakOrLeavesNullWhenAWordIsMissing() throws Exception {
        var editor = editor();
        long ls = lesson();
        long hello = id(create(editor, ls, "Hello", null).andExpect(status().isCreated()).andExpect(jsonPath("$.phones").value("h ə l oʊ")));
        assertEquals("h ə l oʊ", stored(hello));
        create(editor, ls, "in order to", "  ").andExpect(status().isCreated()).andExpect(jsonPath("$.phones").value("ɪ n ɔːɹ d ɚ t uː"));
        long missing = id(create(editor, ls, "hello zzyzxq", null).andExpect(status().isCreated()).andExpect(jsonPath("$.phones").doesNotExist()));
        assertEquals(null, stored(missing));
    }

    @Test
    void createNormalisesEditorPhonesAndRejectsInvalidOnes() throws Exception {
        var editor = editor();
        long ls = lesson();
        create(editor, ls, "zzyzxq", " h  ə l oʊ ").andExpect(status().isCreated()).andExpect(jsonPath("$.phones").value("h ə l oʊ"));
        // "g" Latin gõ từ bàn phím thành "ɡ" IPA của mô hình
        create(editor, ls, "zzyzxg", "g ʊ d").andExpect(status().isCreated()).andExpect(jsonPath("$.phones").value("ɡ ʊ d"));
        for (String bad : new String[] {"HH AH L OW", "h-e-l-l-o", "həloʊ", "ə ".repeat(61)}) {
            create(editor, ls, "bad-" + UUID.randomUUID(), bad).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("glossary_phones_invalid"));
        }
        create(editor, ls, "toolong", "ə ".repeat(201)).andExpect(status().isBadRequest()); // @Size 400
        assertEquals(2, count("select count(*) from lesson_glossary where lesson_id = ?", ls));
    }

    @Test
    void patchKeepsRecomputesOrValidatesPhones() throws Exception {
        var editor = editor();
        long ls = lesson();
        long g = id(create(editor, ls, "hello", "h ɛ l oʊ").andExpect(status().isCreated()));

        // sửa trường khác hoặc chỉ đổi hoa thường: giữ chuỗi âm đã rà
        call(patch(CMS + "/glossary/" + g), editor, Map.of("meaningVi", "xin chào")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("h ɛ l oʊ"));
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phrase", "Hello")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("h ɛ l oʊ"));

        // đổi cụm từ, không gửi phones: tra lại theo cụm mới
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phrase", "world")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("w ɜː l d"));
        // nhập tay, rồi gửi chuỗi trống để tra lại
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phones", "w  ɜː l d z")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("w ɜː l d z"));
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phones", "")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("w ɜː l d"));
        // đổi cụm và nhập tay cùng lúc: lấy bản nhập tay
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phrase", "apple", "phones", "æ p ə l")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phrase").value("apple")).andExpect(jsonPath("$.phones").value("æ p ə l"));

        call(patch(CMS + "/glossary/" + g), editor, Map.of("phones", "æ QQ")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("glossary_phones_invalid"));
        assertEquals("æ p ə l", stored(g));

        // cụm mới có từ không tra được: về null (web ẩn micro)
        call(patch(CMS + "/glossary/" + g), editor, Map.of("phrase", "zzyzxq")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").doesNotExist());
        assertEquals(null, stored(g));
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'LESSON_GLOSSARY' and target_id = ? "
                + "and after_value ->> 'phones' = 'æ p ə l'", String.valueOf(g)));
    }

    private String storedStressed(long id) {
        return jdbc.queryForObject("select stressed_phones from lesson_glossary where id = ?", String.class, id);
    }

    /** D-241, D-242: chuỗi có dấu nhấn để web dựng IPA luôn theo CMUdict của cụm từ, độc lập với chuỗi chấm (espeak). */
    @Test
    void stressedPhonesFollowCmuDictOfThePhrase() throws Exception {
        var editor = editor();
        long ls = lesson();
        long hello = id(create(editor, ls, "Hello", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.phones").value("h ə l oʊ")).andExpect(jsonPath("$.stressedPhones").value("HH AH0 L OW1")));
        assertEquals("HH AH0 L OW1", storedStressed(hello));
        create(editor, ls, "good morning", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.phones").value("ɡ ʊ d m ɔːɹ n ɪ ŋ"))
                .andExpect(jsonPath("$.stressedPhones").value("G UH1 D | M AO1 R N IH0 NG"));

        // sửa tay chuỗi chấm: hiển thị vẫn theo CMUdict của cụm
        call(patch(CMS + "/glossary/" + hello), editor, Map.of("phones", "h ɛ l oʊ")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("h ɛ l oʊ")).andExpect(jsonPath("$.stressedPhones").value("HH AH0 L OW1"));
        // đổi cụm từ: tra lại cả hai; cụm không tra được thì cả hai null
        call(patch(CMS + "/glossary/" + hello), editor, Map.of("phrase", "teacher")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("t iː tʃ ɚ")).andExpect(jsonPath("$.stressedPhones").value("T IY1 CH ER0"));
        call(patch(CMS + "/glossary/" + hello), editor, Map.of("phrase", "zzyzxq")).andExpect(status().isOk());
        assertEquals(null, storedStressed(hello));
        assertEquals(null, stored(hello));
        // cụm ngoài từ điển nhưng người soạn gõ chuỗi chấm: chấm được, không có dấu nhấn để hiển thị
        call(patch(CMS + "/glossary/" + hello), editor, Map.of("phones", "z ɪ z")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phones").value("z ɪ z")).andExpect(jsonPath("$.stressedPhones").doesNotExist());
    }
}
