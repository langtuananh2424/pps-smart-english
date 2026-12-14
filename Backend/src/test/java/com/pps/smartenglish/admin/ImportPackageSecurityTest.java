package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** PR 7b: gói JSON độc hại (quá cỡ, lồng sâu, chuỗi khổng lồ), giới hạn số mục, phân quyền và cách ly giữa các bộ. */
class ImportPackageSecurityTest extends ImportPackageSupport {

    private static final String HEAD = "{\"format\":\"pps-bank/1\",\"questions\":[{\"key\":\"Q1\",\"type\":\"CHOICE_ONE\",\"prompt\":\"p\",";

    private static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private void expectJsonError(Account a, long bank, String body, String code) throws Exception {
        long before = countRows("questions");
        previewRaw(a, bank, utf8(body), "bo.json").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value(code));
        assertEquals(before, countRows("questions"));
    }

    @Test
    void oversizedFileIsRejectedBeforeParsing() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        Arrays.fill(big, (byte) ' ');
        previewRaw(admin, bank, big, "bo.json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_file_too_large"));
    }

    @Test
    void deepNestingHugeStringsAndLongNumbersAreRejected() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        expectJsonError(admin, bank, HEAD + "\"payload\":" + "[".repeat(60) + "]".repeat(60) + "}]}", "import_json");
        expectJsonError(admin, bank, HEAD + "\"explanation\":\"" + "a".repeat(250_000) + "\"}]}", "import_json");
        expectJsonError(admin, bank, HEAD + "\"sortOrder\":" + "9".repeat(40) + "}]}", "import_json");
        // nhiều tầng nhưng vẫn dưới trần (40) thì vào tới bộ kiểm câu, không lỗi phân tích
        previewRaw(admin, bank, utf8(HEAD + "\"payload\":{\"a\":" + "[".repeat(20) + "]".repeat(20) + "}}]}"), "bo.json")
                .andExpect(status().isOk());
    }

    private ResultActions confirmRaw(Account a, long bank, String body) throws Exception {
        return send(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports").contentType(MediaType.APPLICATION_JSON).content(body),
                a.accessToken());
    }

    /** Bước xác nhận đọc thân yêu cầu với cùng trần lồng, chuỗi, số như khi tải file (ConfirmBodyConverter), không ghi gì. */
    @Test
    void confirmBodyHasTheSameParseLimitsAsTheFile() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        List<String> bad = List.of(HEAD + "\"payload\":" + "[".repeat(60) + "]".repeat(60) + "}]}",
                HEAD + "\"explanation\":\"" + "a".repeat(250_000) + "\"}]}",
                HEAD + "\"sortOrder\":" + "9".repeat(40) + "}]}",
                HEAD + "\"payload\":" + "[".repeat(1100) + "]".repeat(1100) + "}]}");
        for (String pkg : bad) {
            confirmRaw(admin, bank, "{\"source\":\"JSON\",\"pkg\":" + pkg + "}").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("import_json"));
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    /** Gói sâu đúng 40 tầng: tải lên đọc được thì xác nhận cũng đọc được (trần cộng 1 cho trường pkg), đi tiếp tới bộ kiểm câu. */
    @Test
    void confirmAcceptsEveryDepthThePreviewAccepts() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String atLimit = HEAD + "\"payload\":" + "[".repeat(37) + "]".repeat(37) + "}]}";
        previewRaw(admin, bank, utf8(atLimit), "bo.json").andExpect(status().isOk());
        confirmRaw(admin, bank, "{\"source\":\"JSON\",\"pkg\":" + atLimit + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_has_errors"));
        String overLimit = HEAD + "\"payload\":" + "[".repeat(38) + "]".repeat(38) + "}]}";
        expectJsonError(admin, bank, overLimit, "import_json");
        confirmRaw(admin, bank, "{\"source\":\"JSON\",\"pkg\":" + overLimit + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_json"));
    }

    @Test
    void oversizedConfirmBodyIsRejectedBeforeParsing() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String body = "{\"source\":\"JSON\",\"pkg\":" + HEAD + "\"sortOrder\":1}]}" + " ".repeat(4 * 1024 * 1024) + "}";
        confirmRaw(admin, bank, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_too_large"));
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    @Test
    void malformedOrForeignJsonIsRejected() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/1\",\"questions\":[", "import_json");
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/1\",\"questions\":[]} {\"x\":1}", "import_json");
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/2\",\"questions\":[]}", "import_format");
        expectJsonError(admin, bank, "{\"questions\":[]}", "import_format");
        expectJsonError(admin, bank, "null", "import_json");
        expectJsonError(admin, bank, "[1,2]", "import_json");
        // id, bankId... không có trong gói: không cho trỏ thẳng vào bản ghi theo id
        previewRaw(admin, bank, utf8(HEAD + "\"id\":1}]}"), "bo.json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_json"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.containsString("id")));
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/1\",\"bankId\":1,\"questions\":[]}", "import_json");
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/1\",\"groups\":[{\"key\":\"G1\",\"id\":5}],\"questions\":[]}", "import_json");
        expectJsonError(admin, bank, "{\"format\":\"pps-bank/1\",\"questions\":[null]}", "import_json");
    }

    @Test
    void tooManyQuestionsOrGroupsAreRejectedOnPreviewAndConfirm() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        List<Map<String, Object>> qs = new ArrayList<>();
        for (int i = 0; i < 501; i++) {
            qs.add(choiceOne("Q" + i, "Câu " + i));
        }
        var many = pkg(List.of(), List.of(), qs);
        previewJson(admin, bank, many).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_too_many_rows"));
        confirmJson(admin, bank, many).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_too_many_rows"));

        List<Map<String, Object>> gs = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            gs.add(m("key", "G" + i, "title", "Nhóm " + i));
        }
        var groups = pkg(List.of(), gs, List.of(choiceOne("Q1", "Câu")));
        previewJson(admin, bank, groups).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_too_many_groups"));
        confirmJson(admin, bank, groups).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_too_many_groups"));
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    @Test
    void confirmBodyMustMatchItsSource() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkgOf(choiceOne("Q1", "Câu"));
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "PASTE", "pkg", pkg))
                .andExpect(status().isBadRequest());
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "JSON"))
                .andExpect(status().isBadRequest());
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "JSON", "pkg",
                m("format", "khac", "questions", List.of()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_format"));
    }

    @Test
    void onlyContentEditorsMayImportOrUndo() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long batch = body(confirmJson(admin, bank, pkgOf(choiceOne("Q1", "Câu"))).andExpect(status().isCreated())).get("batchId").asLong();
        var pkg = pkgOf(choiceOne("Q2", "Câu"));

        for (String role : List.of("STUDENT", "TEACHER", "SUPPORT")) {
            var a = withRole(role);
            previewJson(a, bank, pkg).andExpect(status().isForbidden());
            confirmJson(a, bank, pkg).andExpect(status().isForbidden());
            call(MockMvcRequestBuilders.get(CMS + "/banks/" + bank + "/imports"), a, null).andExpect(status().isForbidden());
            call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), a, null).andExpect(status().isForbidden());
        }
        mvc.perform(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(m("source", "JSON", "pkg", pkg)))).andExpect(status().isUnauthorized());
        var editor = withRole("EDITOR");
        body(confirmJson(editor, bank, pkg).andExpect(status().isCreated()));
        assertEquals("APPLIED", jdbc.queryForObject("select status from import_batches where id = ?", String.class, batch));
    }

    @Test
    void keysNeverReachIntoAnotherBank() throws Exception {
        var admin = admin();
        long a = bank(admin);
        long b = bank(admin);
        confirmJson(admin, a, pkg(List.of(), List.of(m("key", "G1", "title", "Nhóm A", "passageHtml", "<p>A</p>")),
                List.of(in("G1", choiceOne("Q1", "Câu của bộ A"))))).andExpect(status().isCreated());
        long qa = questionId(a, "Q1");

        // cùng khóa ở bộ B: tạo mới, không cập nhật câu bộ A
        JsonNode preview = body(previewJson(admin, b, pkgOf(choiceOne("Q1", "Câu của bộ B"))).andExpect(status().isOk()));
        assertEquals("CREATE", row(preview, "Q1").get("action").asText(), preview::toString);
        confirmJson(admin, b, pkgOf(choiceOne("Q1", "Câu của bộ B"))).andExpect(status().isCreated());
        assertEquals("Câu của bộ A", jdbc.queryForObject("select prompt from questions where id = ?", String.class, qa));
        assertTrue(questionId(b, "Q1") != qa);

        // nhóm của bộ A không tra được từ bộ B
        JsonNode cross = body(previewJson(admin, b, pkgOf(in("G1", choiceOne("Q2", "Trỏ nhóm bộ A")))).andExpect(status().isOk()));
        assertTrue(messages(row(cross, "Q2")).contains("Không tìm thấy nhóm có khóa G1"), cross::toString);
    }

    @Test
    void placementAndMissingBanksAreRejected() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        jdbc.update("update question_banks set purpose = 'PLACEMENT', topic_id = null, mode = 'EXAM', time_limit_sec = 600 where id = ?", bank);
        var pkg = pkgOf(choiceOne("Q1", "Câu"));
        previewJson(admin, bank, pkg).andExpect(status().isBadRequest());
        confirmJson(admin, bank, pkg).andExpect(status().isBadRequest());
        previewJson(admin, 987_654_321L, pkg).andExpect(status().isNotFound());
        confirmJson(admin, 987_654_321L, pkg).andExpect(status().isNotFound());
        call(MockMvcRequestBuilders.post(CMS + "/imports/987654321/undo"), admin, null).andExpect(status().isNotFound());
    }
}
