package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Tester D-202: nhập Nối cặp qua dán nhanh, sheet tên cũ, mã ô ẩn cũ và mẫu mới; kiểm dữ liệu thật ghi vào DB
 * (kiểu, scoring, display, thẻ CONNECTIVE, đáp án) chứ không chỉ kiểu ở bước xem trước.
 */
@TestPropertySource(properties = {"app.import.max-rows=24", "app.import.max-file-bytes=200000", "app.import.max-entry-bytes=400000"})
class CmsImportMatchTesterTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MARKER_COL = 99;

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), PASSWORD);
    }

    private long bank(Account a, boolean ielts) throws Exception {
        long c = insert("courses", Map.of("slug", "mi-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "is_ielts", ielts));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/banks")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("title", "Bộ " + UUID.randomUUID(), "isTrial", false)));
        return body(send(req, a.accessToken()).andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private JsonNode preview(Account a, long bank, byte[] file, String text) throws Exception {
        var req = multipart(CMS + "/banks/" + bank + "/imports/preview");
        if (file != null) {
            req.file(new MockMultipartFile("file", "de.xlsx", XLSX, file));
        } else {
            req.param("text", text);
        }
        return body(send(req, a.accessToken()).andExpect(status().isOk()));
    }

    private void confirm(Account a, long bank, JsonNode preview, String source) throws Exception {
        if (preview.hasNonNull("pkg")) { // Excel: gửi lại cả gói (Phần, Nhóm, khóa) như giao diện
            var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports")
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("source", source, "mode", "ALL_OR_NOTHING", "pkg", preview.get("pkg"))));
            send(req, a.accessToken()).andExpect(status().isCreated());
            return;
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonNode r : preview.get("rows")) {
            if (r.get("question") != null && !r.get("question").isNull()) {
                rows.add(Map.of("line", r.get("line").asInt(), "question", json.convertValue(r.get("question"), Map.class)));
            }
        }
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("source", source, "mode", "ALL_OR_NOTHING", "rows", rows)));
        send(req, a.accessToken()).andExpect(status().isCreated());
    }

    private record Saved(String type, String variant, JsonNode payload, JsonNode key, List<String> tags) {}

    private List<Saved> saved(long bank) throws Exception {
        List<Saved> out = new ArrayList<>();
        for (var r : jdbc.queryForList("select type, variant, payload::text p, answer_key::text k, array_to_string(topic_tags, ',') t from questions where bank_id = ? order by id", bank)) {
            String t = (String) r.get("t");
            out.add(new Saved((String) r.get("type"), (String) r.get("variant"), json.readTree((String) r.get("p")), json.readTree((String) r.get("k")),
                    t == null || t.isEmpty() ? List.of() : List.of(t.split(","))));
        }
        return out;
    }

    private static void sheet(XSSFWorkbook wb, String name, String marker, List<List<String>> rows) {
        var sheet = wb.createSheet(name);
        for (int r = 0; r < rows.size(); r++) {
            Row row = sheet.createRow(r);
            for (int c = 0; c < rows.get(r).size(); c++) {
                row.createCell(c).setCellValue(rows.get(r).get(c));
            }
        }
        if (marker != null) {
            sheet.getRow(0).createCell(MARKER_COL).setCellValue(marker);
        }
    }

    private static byte[] bytes(XSSFWorkbook wb) throws Exception {
        try (wb; var out = new ByteArrayOutputStream()) {
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static final List<List<String>> CONNECTIVE_ROWS = List.of(
            List.of("Đề", "Vế trái 1", "Vế trái 2", "Vế phải 1", "Vế phải 2", "Cặp"),
            List.of("Nối hai vế", "It rained", "He studied", "because he wanted a scholarship.", "so we stayed in.", "1-2, 2-1"));
    private static final List<List<String>> OPTIONS_ROWS = List.of(
            List.of("Đề", "Mục 1", "Mục 2", "Lựa chọn A", "Lựa chọn B", "Lựa chọn C", "Đáp án"),
            List.of("Chọn tiêu đề", "Paragraph one", "Paragraph two", "Cats", "Dogs", "Birds", "1-c, 2-A"));

    private static void assertConnective(Saved s) {
        assertEquals("MATCH", s.type());
        assertEquals(null, s.variant());
        assertEquals("ALL", s.payload().path("scoring").asText(), s.payload().toString());
        assertEquals("LINES", s.payload().path("display").asText(), s.payload().toString());
        assertTrue(s.tags().isEmpty(), s.tags().toString());
        assertEquals(2, s.payload().path("items").size());
        assertEquals(2, s.payload().path("options").size());
        assertFalse(s.payload().has("left") || s.payload().has("right"));
        assertTrue(s.key().has("matches") && !s.key().has("pairs"), s.key().toString());
    }

    private static void assertOptions(Saved s) {
        assertEquals("MATCH", s.type());
        assertEquals(null, s.variant());
        assertFalse(s.payload().has("display"), "mẫu Chọn mục mặc định BUTTONS");
        assertFalse(s.payload().has("scoring"), "không ghi cột Chấm điểm thì PARTIAL (vắng)");
        assertTrue(s.tags().isEmpty(), s.tags().toString());
        assertEquals("Birds", textOf(s.payload().path("options"), s.key().path("matches").path("i1").asText()));
        assertEquals("Cats", textOf(s.payload().path("options"), s.key().path("matches").path("i2").asText()));
    }

    private static String textOf(JsonNode list, String id) {
        for (JsonNode o : list) {
            if (o.path("id").asText().equals(id)) {
                return o.path("text").asText();
            }
        }
        return null;
    }

    @Test
    void legacySheetNamesAndMarkersAreSkippedOrRejectedAndCurrentMarkerImports() throws Exception {
        var a = admin();
        long bank = bank(a, false);
        var wb = new XSSFWorkbook();
        sheet(wb, "Ghép hai vế", null, CONNECTIVE_ROWS);
        sheet(wb, "Chọn mục", null, OPTIONS_ROWS);
        sheet(wb, "Sheet tên lạ 1", "pps:type=CONNECTIVE_MATCH;v=4", CONNECTIVE_ROWS);
        sheet(wb, "Sheet tên lạ 2", "pps:type=MATCH_OPTIONS;v=4", OPTIONS_ROWS);
        sheet(wb, "Mới", "pps:type=MATCH;v=4", OPTIONS_ROWS);
        var preview = preview(a, bank, bytes(wb), null);
        assertEquals(2, preview.get("invalid").asInt(), preview.toString());
        assertEquals(1, preview.get("valid").asInt(), preview.toString());
        assertEquals(2, preview.get("warnings").size());

        var only = new XSSFWorkbook();
        sheet(only, "Mới", "pps:type=MATCH;v=4", OPTIONS_ROWS);
        var ok = preview(a, bank, bytes(only), null);
        assertEquals(0, ok.get("invalid").asInt(), ok.toString());
        confirm(a, bank, ok, "EXCEL");
        var rows = saved(bank);
        assertEquals(1, rows.size());
        assertOptions(rows.get(0));
    }

    @Test
    void pasteArrowLinesBecomeLinesMatch() throws Exception {
        var a = admin();
        long bank = bank(a, false);
        var preview = preview(a, bank, null, """
                # Nối cặp
                Q: Nối hai vế
                It rained -> so we stayed in.
                He studied hard -> because he wanted a scholarship.
                """);
        assertEquals(0, preview.get("invalid").asInt(), preview.toString());
        confirm(a, bank, preview, "PASTE");
        var rows = saved(bank);
        assertEquals(1, rows.size());
        assertConnective(rows.get(0));
        assertEquals("so we stayed in.", textOf(rows.get(0).payload().path("options"), rows.get(0).key().path("matches").path("l1").asText()));
    }

    /** Mẫu MATCH tải về (có mã ô ẩn): dòng ví dụ nhập được, và dữ liệu ra qua lại được nhập lần hai giống hệt. */
    @Test
    void newTemplateSampleRoundTrips() throws Exception {
        var a = admin();
        long bank = bank(a, false);
        byte[] file = send(get(CMS + "/import/templates.xlsx").param("type", "MATCH"), a.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertNotNull(wb.getSheet("Nối cặp"), "file một dạng có sheet của dạng đó");
            assertEquals("Hướng dẫn", wb.getSheetAt(0).getSheetName());
        }
        var first = preview(a, bank, file, null);
        assertEquals(0, first.get("invalid").asInt(), first.toString());
        confirm(a, bank, first, "EXCEL");
        var rows = saved(bank);
        assertTrue(rows.size() >= 2, rows.toString());
        for (Saved x : rows) {
            assertEquals("MATCH", x.type());
            assertTrue(x.payload().has("items") && x.key().has("matches"), x.payload().toString());
        }
        // dòng ví dụ có khóa VD-…: nhập lại cùng file thì mọi câu là SKIP, không tạo bản trùng
        var second = preview(a, bank, file, null);
        assertEquals(rows.size(), second.get("skipped").asInt(), second.toString());
        assertEquals(0, second.get("created").asInt(), second.toString());
    }

    /** Mã IELTS_* cũ ra MATCH kèm biến thể; bộ thường chặn (D-161), không lọt thành câu thường. */
    @Test
    void legacyIeltsMarkerIsRejectedInAPlainBank() throws Exception {
        var a = admin();
        long bank = bank(a, false);
        var wb = new XSSFWorkbook();
        sheet(wb, "IELTS cũ", "pps:type=IELTS_MATCH_HEADINGS;v=4", List.of(List.of("Đề", "Đáp án"), List.of("Paragraph B", "ii")));
        var preview = preview(a, bank, bytes(wb), null);
        assertEquals(1, preview.get("invalid").asInt(), preview.toString());
        assertEquals(0, (int) jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }
}
