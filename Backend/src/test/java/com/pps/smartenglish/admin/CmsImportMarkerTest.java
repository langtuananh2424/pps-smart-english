package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * D-193 (2)(3): nhập Excel nhận dạng theo mã trong ô ẩn (SheetMarker), tên sheet chỉ để đọc; mã giả mạo, mã lạ hay
 * giá trị độc không làm sập và không lộ mã/stack trace; sheet không phải dạng câu bị bỏ qua mà không tính vào trần dòng.
 */
@TestPropertySource(properties = {"app.import.max-rows=40", "app.import.max-file-bytes=200000", "app.import.max-entry-bytes=400000"})
class CmsImportMarkerTest extends ApiTestBase {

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

    private long bank(Account a) throws Exception {
        long c = insert("courses", Map.of("slug", "m-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/banks")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", "Bộ " + UUID.randomUUID(), "isTrial", false)));
        return json.readTree(send(req, a.accessToken()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString())
                .get("id").asLong();
    }

    private ResultActions previewFile(Account a, long bank, byte[] bytes) throws Exception {
        return send(multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", "de.xlsx", XLSX, bytes)),
                a.accessToken());
    }

    private static JsonNode body(ResultActions r, com.fasterxml.jackson.databind.ObjectMapper json) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    /** Một sheet: dòng tiêu đề (kèm ô mã ở cột CV nếu marker khác null) rồi các dòng dữ liệu. */
    private static void sheet(XSSFWorkbook wb, String name, String marker, List<List<String>> rows) {
        var sheet = wb.createSheet(name);
        for (int r = 0; r < rows.size(); r++) {
            var row = sheet.createRow(r);
            for (int c = 0; c < rows.get(r).size(); c++) {
                row.createCell(c).setCellValue(rows.get(r).get(c));
            }
        }
        if (marker != null) {
            (sheet.getRow(0) == null ? sheet.createRow(0) : sheet.getRow(0)).createCell(MARKER_COL).setCellValue(marker);
        }
    }

    private static byte[] bytes(XSSFWorkbook wb) throws Exception {
        try (wb; var out = new ByteArrayOutputStream()) {
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static final List<List<String>> MCQ_ROWS = List.of(
            List.of("Đề", "Lựa chọn A", "Lựa chọn B", "Đáp án đúng"),
            List.of("Hai cộng hai?", "3", "4", "B"));

    @Test
    void templateFileWithEverySheetRenamedStillImportsEveryTypeWithoutWarnings() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] file = send(get(CMS + "/import/templates.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        byte[] renamed;
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            org.junit.jupiter.api.Assertions.assertTrue(wb.getSheetAt(0).isColumnHidden(MARKER_COL), "cột mã phải ẩn");
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                wb.setSheetName(i, "Sheet đổi tên " + i);
            }
            var out = new ByteArrayOutputStream();
            wb.write(out);
            renamed = out.toByteArray();
        }
        var preview = body(previewFile(admin, bank, renamed).andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings", hasSize(0))), json);
        assertEquals(0, preview.get("invalid").asInt(), preview.toString());
        assertEquals(12, java.util.stream.StreamSupport.stream(preview.get("rows").spliterator(), false).filter(r -> "QUESTION".equals(r.path("kind").asText())).map(r -> r.get("type").asText()).distinct().count());
    }

    @Test
    void spoofedMarkerOnSheetWithOtherColumnsGivesRowErrorsNotCrash() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var wb = new XSSFWorkbook();
        sheet(wb, "Trắc nghiệm một đáp án", "pps:type=WRITING;v=4", MCQ_ROWS);
        var r = previewFile(admin, bank, bytes(wb)).andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(0)).andExpect(jsonPath("$.invalid").value(1))
                .andExpect(jsonPath("$.rows[0].valid").value(false));
        String text = r.andReturn().getResponse().getContentAsString();
        assertFalse(text.contains("Exception") || text.contains("at com.pps"), text);
    }

    @Test
    void unknownOrMalformedMarkerProducesPerRowErrorWithoutFallingBackToSheetName() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var wb = new XSSFWorkbook();
        sheet(wb, "Trắc nghiệm một đáp án", "pps:type=NOPE;v=2", MCQ_ROWS);
        sheet(wb, "Lạ 1", "pps:type=MCQ;v=2<script>alert(1)</script>", MCQ_ROWS);
        sheet(wb, "Lạ 2", "pps:type=" + "A".repeat(32_000) + ";v=2", MCQ_ROWS); // chuỗi rất dài
        sheet(wb, "Lạ 3", "pps:type=mcq;v=2", MCQ_ROWS);
        sheet(wb, "Mẫu tương lai", "pps:type=CHOICE_ONE;v=5", MCQ_ROWS);
        var result = previewFile(admin, bank, bytes(wb)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5)).andExpect(jsonPath("$.invalid").value(5))
                .andExpect(jsonPath("$.rows[0].line").value(2))
                .andExpect(jsonPath("$.rows[0].errors[0].code", containsString("import_marker_invalid")));
        assertFalse(result.andReturn().getResponse().getContentAsString().contains("<script>"));
    }

    @Test
    void sheetWithoutMarkerIsSkippedWithWarningWhateverItsName() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var wb = new XSSFWorkbook();
        sheet(wb, "Trắc nghiệm thường", null, MCQ_ROWS); // tên mẫu cũ
        sheet(wb, "Trắc nghiệm một đáp án", null, MCQ_ROWS); // nhãn chuẩn nhưng thiếu mã
        sheet(wb, "Có mã", "pps:type=CHOICE_ONE;v=4", MCQ_ROWS);
        previewFile(admin, bank, bytes(wb)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.rows[0].type").value("CHOICE_ONE"))
                .andExpect(jsonPath("$.warnings", hasSize(2)))
                .andExpect(jsonPath("$.warnings[0]", containsString("Trắc nghiệm thường")));
    }

    @Test
    void markerOnlyCountsInHeaderRow() throws Exception {
        // ô mã chỉ nằm ở dòng tiêu đề (SheetMarker); ô cột CV của dòng dữ liệu không được đổi dạng cả sheet
        var admin = admin();
        long bank = bank(admin);
        var wb = new XSSFWorkbook();
        sheet(wb, "Trắc nghiệm một đáp án", "pps:type=CHOICE_ONE;v=4", MCQ_ROWS);
        wb.getSheetAt(0).getRow(1).createCell(MARKER_COL).setCellValue("pps:type=WRITING;v=2");
        previewFile(admin, bank, bytes(wb)).andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].type").value("CHOICE_ONE")).andExpect(jsonPath("$.rows[0].valid").value(true));
    }

    @Test
    void ignoredNonQuestionSheetDoesNotCountTowardRowLimit() throws Exception {
        // sheet "Ghi chú" dài (hướng dẫn, nháp) trước đây bị bỏ qua mà không đọc; không được làm hỏng cả lần nhập
        var admin = admin();
        long bank = bank(admin);
        var wb = new XSSFWorkbook();
        var notes = new java.util.ArrayList<List<String>>();
        for (int i = 0; i < 40; i++) {
            notes.add(List.of("ghi chú " + i));
        }
        sheet(wb, "Ghi chú", null, notes);
        sheet(wb, "Trắc nghiệm một đáp án", "pps:type=CHOICE_ONE;v=4", MCQ_ROWS);
        previewFile(admin, bank, bytes(wb)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.warnings", hasItem(containsString("Ghi chú"))));
    }

    @Test
    void validationMessagesUseLabelsNotEnumCodes() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        // dạng cần nhóm (IELTS) qua API tạo câu đơn: thông báo không lộ mã enum
        var req = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("type", "GAP_FILL", "variant", "NOTE", "prompt", "x", "payload", Map.of("slot", "s1", "mode", "TYPE"), "answerKey", Map.of("accepted", List.of("x")))));
        String text = send(req, admin.accessToken()).andExpect(status().is4xxClientError()).andReturn().getResponse().getContentAsString();
        assertFalse(text.contains("NOTE\""), text);
        assertFalse(text.contains("Exception"), text);
    }

    @Test
    void studentCannotDownloadTemplatesOrPreviewImport() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var student = register(newEmail(), PASSWORD);
        var wb = new XSSFWorkbook();
        sheet(wb, "x", "pps:type=MCQ;v=2", MCQ_ROWS);
        byte[] file = bytes(wb);
        send(get(CMS + "/import/templates.xlsx").param("type", "CHOICE_ONE"), student.accessToken()).andExpect(status().isForbidden());
        send(get(CMS + "/import/templates"), student.accessToken()).andExpect(status().isForbidden());
        previewFile(student, bank, file).andExpect(status().isForbidden());
        mvc.perform(get(CMS + "/import/templates.xlsx")).andExpect(status().isUnauthorized());
    }
}
