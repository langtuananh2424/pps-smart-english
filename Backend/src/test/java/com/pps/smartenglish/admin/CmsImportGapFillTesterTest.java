package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;

/**
 * Tester D-202: file nhập cũ (mã FILL_TEXT, WORD_BANK, CONNECTIVE_CLOZE; sheet "Hộp từ", "Điền từ") ra đúng GAP_FILL; mẫu mới tải về
 * nhập lại được với đúng dữ liệu; biến thể IELTS-only nhập vào bộ thường bị chặn (D-161).
 */
class CmsImportGapFillTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private long bank(boolean ielts) {
        long c = insert("courses", Map.of("slug", "gi-" + UUID.randomUUID(), "title", "K", "status", "PUBLISHED", "is_ielts", ielts));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "status", "PUBLISHED"));
        return insert("question_banks", Map.of("topic_id", t, "title", "B", "mode", "PRACTICE"));
    }

    private JsonNode preview(Account a, long bank, byte[] file) throws Exception {
        var res = send(multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", "f.xlsx", XLSX, file)),
                a.accessToken()).andExpect(status().isOk());
        return json.readTree(res.andReturn().getResponse().getContentAsString());
    }

    private static void sheet(XSSFWorkbook wb, String name, String marker, List<List<String>> rows) {
        var s = wb.createSheet(name);
        for (int r = 0; r < rows.size(); r++) {
            var row = s.createRow(r);
            for (int c = 0; c < rows.get(r).size(); c++) {
                row.createCell(c).setCellValue(rows.get(r).get(c));
            }
        }
        if (marker != null) {
            s.getRow(0).createCell(99).setCellValue(marker);
        }
    }

    private static byte[] bytes(XSSFWorkbook wb) throws Exception {
        try (wb; var out = new ByteArrayOutputStream()) {
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static JsonNode j(String s) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(s.replace('\'', '"'));
    }

    private static final List<List<String>> FILL = List.of(List.of("Đề", "Đáp án chấp nhận", "Số từ tối đa"),
            List.of("The capital of France is ___.", "Paris | the city of Paris", "4"));
    private static final List<List<String>> WORDS = List.of(List.of("Đề", "Hộp từ", "Đáp án chỗ 1", "Đáp án chỗ 2", "Cách chấm"),
            List.of("The {1} sat on the {2}.", "cat | Mat | sky", "CAT", " mat ", "Cả câu"));
    private static final List<List<String>> CLOZE = List.of(List.of("Đề", "Đáp án chỗ 1", "Đáp án chỗ 2"),
            List.of("He stayed home {1} it rained. {2} he was ill.", "because | since", "Although"));

    private static void assertFill(JsonNode q) throws Exception {
        assertEquals("GAP_FILL", q.get("type").asText());
        assertEquals("The capital of France is ___.", q.get("prompt").asText());
        assertEquals(j("{'gaps':[{'id':'1','mode':'TYPE','maxWords':4}]}"), q.get("payload"));
        assertEquals(j("{'gaps':{'1':{'accepted':['Paris','the city of Paris']}}}"), q.get("answerKey"));
    }

    private static void assertWords(JsonNode q) throws Exception {
        assertEquals("GAP_FILL", q.get("type").asText());
        assertEquals(j("{'text':'The {1} sat on the {2}.','gaps':[{'id':'1','mode':'BANK'},{'id':'2','mode':'BANK'}],'scoring':'ALL',"
                + "'bank':{'words':[{'id':'w1','text':'cat'},{'id':'w2','text':'Mat'},{'id':'w3','text':'sky'}]}}"), sorted(q.get("payload")));
        assertEquals(j("{'gaps':{'1':{'option':'w1'},'2':{'option':'w2'}}}"), q.get("answerKey"));
    }

    private static void assertCloze(JsonNode q) throws Exception {
        assertEquals("GAP_FILL", q.get("type").asText());
        assertEquals("ALL", q.at("/payload/scoring").asText(), "điền từ nối cũ chấm cả câu");
        assertEquals("CONNECTIVE", q.at("/topicTags/0").asText());
        assertEquals(j("{'gaps':{'1':{'accepted':['because','since']},'2':{'accepted':['Although']}}}"), q.get("answerKey"));
        assertEquals(2, q.at("/payload/gaps").size());
    }

    /** So payload không phụ thuộc thứ tự trường (bank có thể kèm reuse mặc định hay không). */
    private static JsonNode sorted(JsonNode payload) {
        var copy = (com.fasterxml.jackson.databind.node.ObjectNode) payload.deepCopy();
        if (copy.has("bank")) {
            ((com.fasterxml.jackson.databind.node.ObjectNode) copy.get("bank")).remove("reuse");
        }
        return copy;
    }

    @Test
    void legacyMarkersAndSheetNamesImportAsGapFill() throws Exception {
        var admin = admin();
        long bank = bank(false);
        var wb = new XSSFWorkbook();
        sheet(wb, "A1", "pps:type=FILL_TEXT;v=2", FILL);
        sheet(wb, "A2", "pps:type=WORD_BANK;v=3", WORDS);
        sheet(wb, "A3", "pps:type=CONNECTIVE_CLOZE;v=1", CLOZE);
        sheet(wb, "Điền chữ", null, FILL);
        sheet(wb, "Hộp từ", null, WORDS);
        sheet(wb, "Điền từ", null, CLOZE);
        var p = preview(admin, bank, bytes(wb));
        assertEquals(0, p.get("invalid").asInt(), p.toString());
        var rows = p.get("rows");
        assertEquals(6, rows.size());
        assertFill(rows.get(0).get("question"));
        assertWords(rows.get(1).get("question"));
        assertCloze(rows.get(2).get("question"));
        assertFill(rows.get(3).get("question"));
        assertWords(rows.get(4).get("question"));
        assertCloze(rows.get(5).get("question"));
    }

    /** Mẫu cũ của "Điền từ" nhận "{ 1 }" (có khoảng trắng); nay không được lặng lẽ thành câu một chỗ trống có ngoặc trong đề. */
    @Test
    void legacyClozeWithSpacedPlaceholderIsNotSilentlyMisread() throws Exception {
        var admin = admin();
        long bank = bank(false);
        var wb = new XSSFWorkbook();
        sheet(wb, "Điền từ", null, List.of(List.of("Đề", "Đáp án chỗ 1"), List.of("I stayed home { 1 } it rained.", "because")));
        var row = preview(admin, bank, bytes(wb)).get("rows").get(0);
        if (row.get("valid").asBoolean()) {
            assertTrue(row.at("/question/payload/text").isTextual(), "phải là chỗ trống trong đoạn, không phải ô sau đề: " + row);
        }
    }

    @Test
    void ieltsOnlyVariantImportIsLockedToIeltsBanks() throws Exception {
        var admin = admin();
        var rows = List.of(List.of("Đề", "Biến thể", "Đáp án chấp nhận"),
                List.of("The dam was built in {1}.", "SENTENCE", ""),
                List.of("Who built it?", "short", "the Romans"),
                List.of("Name?", "FORM", "Tom"),
                List.of("Name one colour.", "", "red"));
        var withGap = new java.util.ArrayList<>(rows);
        withGap.set(0, List.of("Đề", "Biến thể", "Đáp án chấp nhận", "Đáp án chỗ 1"));
        withGap.set(1, List.of("The dam was built in {1}.", "SENTENCE", "", "1990"));
        for (boolean ielts : new boolean[] {false, true}) {
            var wb = new XSSFWorkbook();
            sheet(wb, "Điền chỗ trống", "pps:type=GAP_FILL;v=3", withGap);
            var r = preview(admin, bank(ielts), bytes(wb)).get("rows");
            assertEquals(!ielts ? false : true, r.get(0).get("valid").asBoolean(), r.get(0).toString());
            assertEquals(!ielts ? false : true, r.get(1).get("valid").asBoolean(), r.get(1).toString());
            assertFalse(r.get(2).get("valid").asBoolean(), "FORM cần chỗ trống trong bố cục: " + r.get(2));
            assertTrue(r.get(3).get("valid").asBoolean(), r.get(3).toString());
            if (ielts) {
                assertEquals("SHORT", r.at("/1/question/variant").asText());
            } else {
                assertEquals("type", r.at("/0/errors/0/field").asText());
            }
        }
    }

    @Test
    void downloadedGapFillTemplateReimportsWithTheSampleData() throws Exception {
        var admin = admin();
        long bank = bank(false);
        byte[] file = send(get(CMS + "/import/templates.xlsx").param("type", "GAP_FILL"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals(1, wb.getNumberOfSheets());
        }
        var p = preview(admin, bank, file);
        assertEquals(0, p.get("invalid").asInt(), p.toString());
        var rows = p.get("rows");
        assertEquals(3, rows.size());
        var one = rows.get(0).get("question");
        assertEquals("The capital of France is ___.", one.get("prompt").asText());
        assertEquals(j("{'gaps':[{'id':'1','mode':'TYPE','maxWords':1}]}"), one.get("payload"));
        assertEquals(j("{'gaps':{'1':{'accepted':['Paris']}}}"), one.get("answerKey"));
        var cloze = rows.get(1).get("question");
        assertEquals("He stayed home {1} it rained. {2} he was ill, he went out.", cloze.at("/payload/text").asText());
        assertEquals(j("{'gaps':{'1':{'accepted':['because','since']},'2':{'accepted':['Although','Though']}}}"), cloze.get("answerKey"));
        var words = rows.get(2).get("question");
        assertEquals(j("{'gaps':{'1':{'option':'w1'},'2':{'option':'w2'}}}"), words.get("answerKey"));
        assertEquals(3, words.at("/payload/bank/words").size());
        assertEquals("BANK", words.at("/payload/gaps/0/mode").asText());
    }
}
