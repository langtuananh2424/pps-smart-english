package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.support.ApiTestBase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * PR 7a (D-204 mục 3, D-205 mục 2, bulk-import-spec 11a): mẫu cũ (tên sheet, marker v1/v2, mã kiểu cũ, tiêu đề dán nhanh cũ)
 * bị từ chối rõ bằng tiếng Việt, không 500, không nhập sai kiểu; mẫu mới vẫn đủ; hoàn tác lô không vấp khóa ngoại.
 */
@TestPropertySource(properties = {"app.import.max-rows=40", "app.import.max-file-bytes=200000", "app.import.max-entry-bytes=400000"})
class ImportLegacyRemovalTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MARKER_COL = 99;
    private static final String BAD_MARKER = "Mã dạng hoặc phiên bản trong mẫu không hợp lệ, hãy tải file mẫu mới";

    private static MockHttpServletRequestBuilder post(String url) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
    }

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private long bank(Account a) throws Exception {
        long c = insert("courses", Map.of("slug", "lr-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        return body(call(post(CMS + "/topics/" + topic + "/banks"), a, Map.of("title", "Bộ " + UUID.randomUUID(), "isTrial", false))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return send(req, a.accessToken());
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions previewPaste(Account a, long bank, String text) throws Exception {
        return send(multipart(CMS + "/banks/" + bank + "/imports/preview").param("text", text), a.accessToken());
    }

    private ResultActions previewFile(Account a, long bank, byte[] bytes) throws Exception {
        return send(multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", "de.xlsx", XLSX, bytes)),
                a.accessToken());
    }

    private ResultActions confirm(Account a, long bank, JsonNode preview, String source, String mode) throws Exception {
        if (preview.hasNonNull("pkg")) { // Excel: gửi lại cả gói (Phần, Nhóm, khóa) như giao diện
            return call(post(CMS + "/banks/" + bank + "/imports"), a, Map.of("source", source, "mode", mode, "pkg", preview.get("pkg")));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonNode r : preview.get("rows")) {
            if (r.hasNonNull("question")) {
                rows.add(Map.of("line", r.get("line").asInt(), "question", json.convertValue(r.get("question"), Map.class)));
            }
        }
        return call(post(CMS + "/banks/" + bank + "/imports"), a, Map.of("source", source, "mode", mode, "rows", rows));
    }

    private static byte[] oneSheet(String name, String marker, List<List<String>> rows) throws Exception {
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            addSheet(wb, name, marker, rows);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void addSheet(XSSFWorkbook wb, String name, String marker, List<List<String>> rows) {
        var sheet = wb.createSheet(name);
        for (int r = 0; r < rows.size(); r++) {
            var row = sheet.createRow(r);
            for (int c = 0; c < rows.get(r).size(); c++) {
                row.createCell(c).setCellValue(rows.get(r).get(c));
            }
        }
        if (marker != null) {
            sheet.getRow(0).createCell(MARKER_COL).setCellValue(marker);
        }
    }

    private static final List<List<String>> MCQ_ROWS = List.of(
            List.of("Đề", "Lựa chọn A", "Lựa chọn B", "Đáp án đúng"), List.of("Hai cộng hai?", "3", "4", "B"));

    // ---- 1. mẫu cũ bị từ chối gọn ----

    @Test
    void oldMarkerVersionsAndOldTypeCodesGiveRowErrorNot500() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        for (String marker : List.of("pps:type=CHOICE_ONE;v=1", "pps:type=CHOICE_ONE;v=2", "pps:type=CHOICE_ONE;v=3", "pps:type=CHOICE_ONE;v=5",
                "pps:type=CHOICE_ONE;v=0", "pps:type=CHOICE_ONE;v=99999999999", "pps:type=GRAMMAR_BUILD;v=4",
                "pps:type=CONNECTIVE_MATCH;v=4", "pps:type=CONNECTIVE_CLOZE;v=4", "pps:type=IELTS_MATCH_HEADINGS;v=4",
                "pps:type=IELTS_TFNG;v=4", "pps:type=MCQ;v=4", "pps:type=LISTEN_RECORD;v=4", "pps:type=SPEAKING_REFLEX;v=4",
                "pps:type=GRAMMAR_BUILD;v=2", "pps:type=IELTS_MATCH_HEADINGS;v=1")) {
            previewFile(admin, bank, oneSheet("Trắc nghiệm một đáp án", marker, MCQ_ROWS)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.valid").value(0)).andExpect(jsonPath("$.invalid").value(1))
                    .andExpect(jsonPath("$.rows[0].type").doesNotExist())
                    .andExpect(jsonPath("$.rows[0].errors[0].message").value(BAD_MARKER));
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    @Test
    void oldSheetNamesAndEnumNamesWithoutMarkerAreSkippedWithWarning() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var names = List.of("Trắc nghiệm thường", "Ghép hai vế", "IELTS_MATCH_HEADINGS", "Xếp khối", "CHOICE_ONE", "True False Not Given",
                "Đúng - Sai");
        byte[] file;
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            for (String n : names) {
                addSheet(wb, n, null, MCQ_ROWS);
            }
            addSheet(wb, "Có mã", "pps:type=CHOICE_ONE;v=4", MCQ_ROWS);
            wb.write(out);
            file = out.toByteArray();
        }
        previewFile(admin, bank, file).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].sheet").value("Có mã"))
                .andExpect(jsonPath("$.warnings", hasSize(names.size())))
                .andExpect(jsonPath("$.warnings", everyItem(containsString("thiếu mã dạng câu hỏi trong mẫu"))));
    }

    @Test
    void oldPasteHeadingsAreRejectedNot500AndNotImportedAsAnotherType() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        for (String heading : List.of("Trắc nghiệm", "Trắc nghiệm thường", "MCQ", "CONNECTIVE_MCQ", "Điền từ", "CONNECTIVE_CLOZE", "Ghép",
                "Ghép hai vế", "CONNECTIVE_MATCH", "Xếp khối", "GRAMMAR_BUILD", "LETTER_ORDER", "IELTS_MATCH_HEADINGS", "Chọn mục",
                "Hộp từ", "Điền chữ", "FILL_TEXT", "WORD_BANK")) {
            previewPaste(admin, bank, "# " + heading + "\nQ: a / b\nA) x\n*B) y\n").andExpect(status().isOk())
                    .andExpect(jsonPath("$.valid").value(0)).andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.rows[0].errors[0].message", containsString("chưa hỗ trợ dán nhanh")))
                    .andExpect(jsonPath("$.rows[0].errors[0].message", containsString("Trắc nghiệm một đáp án")));
        }
    }

    @Test
    void oldTrueFalseColumnAndSpacedGapPlaceholderGiveClearErrors() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        // cột "Bộ lựa chọn" cũ không còn đọc: báo đúng cột Biến thể
        previewFile(admin, bank, oneSheet("Đúng Sai", "pps:type=TRUE_FALSE;v=4",
                List.of(List.of("Đề", "Bộ lựa chọn", "Đáp án"), List.of("The sun rises in the west.", "TF", "F"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valid").value(0))
                .andExpect(jsonPath("$.rows[0].errors[0].field").value("Biến thể"));
        // "{ 1 }" có khoảng trắng (mẫu cũ chuẩn hóa) giờ là lỗi dòng, không 500
        previewPaste(admin, bank, "# Điền chỗ trống\nQ: He { 1 } here.\n1: is\n").andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(0)).andExpect(jsonPath("$.rows[0].errors[0].message").isNotEmpty());
    }

    // ---- 2. mẫu mới vẫn đủ ----

    @Test
    void renamedTemplateFileImportsAndConfirmsEveryType() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] file = send(get(CMS + "/import/templates.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        byte[] renamed;
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file)); var out = new ByteArrayOutputStream()) {
            assertEquals(15, wb.getNumberOfSheets()); // Hướng dẫn, Phần, Nhóm và 12 dạng (D-240 thêm Đọc to từ)
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                wb.setSheetName(i, "Trắc nghiệm thường " + i); // cả tên cũ cũng không làm đổi dạng
            }
            wb.write(out);
            renamed = out.toByteArray();
        }
        var preview = body(previewFile(admin, bank, renamed).andExpect(status().isOk()).andExpect(jsonPath("$.warnings", hasSize(0))));
        assertEquals(0, preview.get("invalid").asInt(), preview.toString());
        assertEquals(12, java.util.stream.StreamSupport.stream(preview.get("rows").spliterator(), false).filter(r -> "QUESTION".equals(r.path("kind").asText())).map(r -> r.get("type").asText()).distinct().count());
        // imported chỉ đếm câu; dòng Phần P1 và Nhóm G1 của file mẫu cũng hợp lệ nhưng không phải câu
        long questions = java.util.stream.StreamSupport.stream(preview.get("rows").spliterator(), false)
                .filter(r -> "QUESTION".equals(r.path("kind").asText())).count();
        assertEquals(questions + 2, preview.get("valid").asInt(), preview.toString());
        confirm(admin, bank, preview, "EXCEL", "ALL_OR_NOTHING").andExpect(status().isCreated()).andExpect(jsonPath("$.imported").value((int) questions));
        assertEquals(1, jdbc.queryForObject("select count(*) from question_groups where bank_id = ? and external_key = 'G1'", Integer.class, bank));
    }

    @Test
    void pasteFourTypesWithTopicTagsKeepsGapFillAndMatchBehaviour() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String text = """
                # Trắc nghiệm một đáp án
                Q: She was tired ___ she kept working.
                A) because
                *B) although
                Thẻ: OTHER_COMMON
                Thẻ chủ đề: Từ nối

                # Điền chỗ trống
                Q: He stayed home {1} it rained.
                1: because | since
                Thẻ chủ đề: CONNECTIVE

                # Nối cặp
                Q: Nối hai vế
                cause -> effect
                rain -> wet

                # Sắp xếp
                Q: She / has / lived / here
                Thẻ chủ đề: Ngữ pháp
                """;
        var preview = body(previewPaste(admin, bank, text).andExpect(status().isOk()).andExpect(jsonPath("$.invalid").value(0))
                .andExpect(jsonPath("$.warnings", hasSize(0))));
        confirm(admin, bank, preview, "PASTE", "ALL_OR_NOTHING").andExpect(status().isCreated()).andExpect(jsonPath("$.imported").value(4));
        var q = body(call(get(CMS + "/banks/" + bank), admin, null).andExpect(status().isOk())).get("questions");
        assertEquals(List.of("CHOICE_ONE", "GAP_FILL", "MATCH", "ORDER"), q.findValues("type").stream().map(JsonNode::asText).toList());
        assertEquals("CONNECTIVE", q.at("/0/topicTags/0").asText());
        assertEquals("OTHER_COMMON", q.at("/0/grammarElementCodes/0").asText());
        assertEquals("CONNECTIVE", q.at("/1/topicTags/0").asText());
        assertTrue(q.at("/1/payload/scoring").isMissingNode(), "GAP_FILL dán nhanh không còn tự chấm cả câu");
        assertEquals("ALL", q.at("/2/payload/scoring").asText());
        assertEquals("LINES", q.at("/2/payload/display").asText());
        assertEquals(0, q.at("/2/topicTags").size(), "MATCH dán nhanh không còn tự gắn CONNECTIVE");
        assertEquals("GRAMMAR", q.at("/3/topicTags/0").asText());
    }

    // ---- 3. hoàn tác lô ----

    /**
     * Mọi khóa ngoại tới questions phải được hoàn tác xử lý: hoặc ON DELETE CASCADE, hoặc bị xóa trước (choices, thẻ ngữ pháp),
     * hoặc nằm trong usedQuestionIds (câu được ẩn). Bảng mới có FK mà quên thêm thì hoàn tác sẽ lỗi khóa ngoại.
     */
    @Test
    void everyForeignKeyToQuestionsIsHandledByUndo() throws Exception {
        Set<String> deletedFirst = Set.of("question_choices", "question_grammar_tags"); // ImportUndoService xóa trước
        String usedSql = QuestionRepository.class.getMethod("usedQuestionIds", java.util.Collection.class).getAnnotation(Query.class).value();
        var rows = jdbc.queryForList("""
                select cl.relname as tbl, c.confdeltype as del from pg_constraint c join pg_class cl on cl.oid = c.conrelid
                where c.contype = 'f' and c.confrelid = 'questions'::regclass""");
        Set<String> missing = new HashSet<>();
        for (var r : rows) {
            String del = String.valueOf(r.get("del"));
            String tbl = (String) r.get("tbl");
            if (!"c".equals(del) && !deletedFirst.contains(tbl) && !usedSql.matches("(?s).*\\bfrom " + tbl + "\\b.*")) {
                missing.add(tbl);
            }
        }
        assertTrue(missing.isEmpty(), "bảng có FK tới questions chưa được hoàn tác xử lý: " + missing);
    }

    @Test
    void undoDeletesUnusedQuestionsWithChoicesTagsAndHintsAndRespectsAlreadyUndone() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var preview = body(previewPaste(admin, bank, """
                # Trắc nghiệm một đáp án
                Q: Câu có thẻ
                A) a
                *B) b
                Thẻ: OTHER_COMMON
                Thẻ chủ đề: Từ nối
                """).andExpect(status().isOk()));
        long batch = body(confirm(admin, bank, preview, "PASTE", "ALL_OR_NOTHING").andExpect(status().isCreated())).get("batchId").asLong();
        long qid = jdbc.queryForObject("select id from questions where import_batch_id = ?", Long.class, batch);
        jdbc.update("insert into question_hints (question_id, sort_order, content) values (?, 0, 'gợi ý')", qid);
        assertTrue(jdbc.queryForObject("select count(*) from question_grammar_tags where question_id = ?", Integer.class, qid) > 0);

        call(post(CMS + "/imports/" + batch + "/undo"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.deleted").value(1)).andExpect(jsonPath("$.archived").value(0));
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where id = ?", Integer.class, qid));
        assertEquals(0, jdbc.queryForObject("select count(*) from question_choices where question_id = ?", Integer.class, qid));
        assertEquals(0, jdbc.queryForObject("select count(*) from question_hints where question_id = ?", Integer.class, qid));
        call(post(CMS + "/imports/" + batch + "/undo"), admin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("import_already_undone"));
        call(post(CMS + "/imports/abc/undo"), admin, null).andExpect(status().isNotFound());
    }
}
