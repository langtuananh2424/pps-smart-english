package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester D-240: câu Đọc to từ qua Excel và gói JSON. Xuất rồi nhập lại là Bỏ qua (tiêu chí 5), xóa ô Chuỗi âm vẫn Bỏ qua vì máy chủ
 * tra lại đúng chuỗi cũ, sửa ô Từ thì Cập nhật với chuỗi âm mới; bộ chế độ thi báo lỗi dòng, payload sai không gây 500.
 */
class PronounceWordExportTesterTest extends ImportPackageSupport {

    private static final String SHEET = "Đọc to từ";

    private static Map<String, Object> word(String key, Map<String, Object> payload) {
        return m("key", key, "type", "PRONOUNCE_WORD", "prompt", "Đọc to từ sau.", "payload", payload);
    }

    private byte[] export(Account a, long bank) throws Exception {
        return send(get(CMS + "/banks/" + bank + "/export.xlsx"), a.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    private JsonNode previewXlsx(Account a, long bank, byte[] data) throws Exception {
        return body(previewRaw(a, bank, data, "bo.xlsx").andExpect(status().isOk()));
    }

    private ResultActions confirmExcel(Account a, long bank, JsonNode preview) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), a,
                m("source", "EXCEL", "mode", "ALL_OR_NOTHING", "pkg", preview.get("pkg")));
    }

    private String phones(long bank, String key) {
        return jdbc.queryForObject("select payload->>'phones' from questions where id = ?", String.class, questionId(bank, key));
    }

    @Test
    void exportReimportIsAllSkippedAndEditingTheWordUpdatesOnlyThatRow() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkgOf(word("W1", m("word", "comfortable")), word("W2", m("word", "schedule", "phones", "S K EH1 JH UH0 L"))))
                .andExpect(status().isCreated());

        byte[] file = export(admin, bank);
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertNotNull(wb.getSheet(SHEET), "sheet riêng cho dạng Đọc to từ");
        }
        assertEquals("comfortable", cell(file, "W1", "Từ"));
        assertEquals("K AH M F ER T AH B AH L", cell(file, "W1", "Chuỗi âm"));
        assertEquals("S K EH JH UH L", cell(file, "W2", "Chuỗi âm"), "xuất chuỗi đã chuẩn hóa đang lưu");

        JsonNode again = previewXlsx(admin, bank, file);
        assertEquals(0, again.get("invalid").asInt(), again::toString);
        assertEquals(2, again.get("skipped").asInt(), again::toString);
        assertEquals(0, again.get("created").asInt(), again::toString);
        assertEquals(0, again.get("updated").asInt(), again::toString);

        // xóa ô Chuỗi âm của từ tra được: máy chủ tra lại ra đúng chuỗi cũ nên vẫn là Bỏ qua
        JsonNode blanked = previewXlsx(admin, bank, editCell(file, "W1", "Chuỗi âm", ""));
        assertEquals(0, blanked.get("invalid").asInt(), blanked::toString);
        assertEquals("SKIP", row(blanked, "W1").get("action").asText(), blanked::toString);

        // đổi từ và xóa chuỗi âm: chỉ W1 cập nhật, chuỗi âm mới lấy từ CMUdict
        byte[] edited = editCell(editCell(file, "W1", "Từ", "dog"), "W1", "Chuỗi âm", "");
        JsonNode changed = previewXlsx(admin, bank, edited);
        assertEquals(0, changed.get("invalid").asInt(), changed::toString);
        assertEquals("UPDATE", row(changed, "W1").get("action").asText(), changed::toString);
        assertEquals("SKIP", row(changed, "W2").get("action").asText(), changed::toString);
        confirmExcel(admin, bank, changed).andExpect(status().isCreated());
        assertEquals("D AO G", phones(bank, "W1"));
        assertEquals("S K EH JH UH L", phones(bank, "W2"));

        // từ lạ không có chuỗi âm trong Excel: lỗi đúng dòng, không phải lỗi cả file
        JsonNode unknown = previewXlsx(admin, bank, editCell(editCell(file, "W2", "Từ", "zzqxw"), "W2", "Chuỗi âm", ""));
        assertFalse(row(unknown, "W2").get("valid").asBoolean(), unknown::toString);
        assertTrue(messages(row(unknown, "W2")).contains("payload.phones"), unknown::toString);
    }

    @Test
    void jsonImportIntoAnExamModeBankReportsTheRowNotTheWholeRequest() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        jdbc.update("update question_banks set mode = 'EXAM' where id = ?", bank);
        var pkg = pkgOf(word("W1", m("word", "cat")), choiceOne("C1", "Chọn một"));
        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertFalse(row(preview, "W1").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "W1")).startsWith("type"), preview::toString);
        assertTrue(row(preview, "C1").get("valid").asBoolean(), preview::toString);

        confirmJson(admin, bank, pkg).andExpect(status().isBadRequest());
        JsonNode result = body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        assertNotNull(skippedRef(result, "questions[0]"), result::toString);
        assertEquals(0, count("select count(*) from questions where bank_id = ? and type = 'PRONOUNCE_WORD'", bank));
        assertEquals(1, count("select count(*) from questions where bank_id = ?", bank));
    }

    @Test
    void malformedPayloadsAreRowErrorsNeverServerErrors() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var pkg = pkgOf(
                m("key", "B1", "type", "PRONOUNCE_WORD", "prompt", "p", "payload", "cat"),
                word("B2", m("word", 5)),
                word("B3", m("word", "cat", "phones", List.of("K", "AE", "T"))),
                word("B4", m("word", "a".repeat(101), "phones", "K AE T")),
                word("B5", m("word", "long", "phones", String.join(" ", java.util.Collections.nCopies(61, "AH")))),
                word("B6", m("word", "cat", "phones", "K AE T", "extra", 1)),
                m("key", "B7", "type", "PRONOUNCE_WORD", "prompt", "p", "payload", m("word", "cat"), "answerKey", m("score", 80)),
                m("key", "B8", "type", "PRONOUNCE_WORD", "prompt", "p"),
                word("OK", m("word", "Cat ")));
        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        for (String key : List.of("B1", "B2", "B3", "B4", "B5", "B6", "B7", "B8")) {
            assertFalse(row(preview, key).get("valid").asBoolean(), key + ": " + preview);
        }
        assertTrue(row(preview, "OK").get("valid").asBoolean(), preview::toString);
        confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated());
        assertEquals("K AE T", phones(bank, "OK"));
        assertEquals("Cat", jdbc.queryForObject("select payload->>'word' from questions where id = ?", String.class, questionId(bank, "OK")));
    }

    // ---- đọc/sửa file xuất (như BankExportTest) ----

    private static String cell(byte[] file, String key, String column) throws Exception {
        String[] found = new String[1];
        visit(file, key, column, c -> found[0] = c == null ? "" : new DataFormatter().formatCellValue(c));
        return found[0];
    }

    private static byte[] editCell(byte[] file, String key, String column, String value) throws Exception {
        return visit(file, key, column, c -> {
            var row = c.getRow();
            int col = c.getColumnIndex();
            row.removeCell(c);
            if (!value.isEmpty()) {
                row.createCell(col).setCellValue(value);
            }
        });
    }

    private static byte[] visit(byte[] file, String key, String column, java.util.function.Consumer<Cell> action) throws Exception {
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file)); var out = new ByteArrayOutputStream()) {
            DataFormatter f = new DataFormatter();
            for (Sheet sheet : wb) {
                Row head = sheet.getRow(0);
                if (head == null) {
                    continue;
                }
                int keyCol = -1;
                int target = -1;
                for (var c : head) {
                    String name = f.formatCellValue(c);
                    if ("Khóa câu".equals(name)) {
                        keyCol = c.getColumnIndex();
                    }
                    if (column.equals(name)) {
                        target = c.getColumnIndex();
                    }
                }
                if (keyCol < 0 || target < 0) {
                    continue;
                }
                for (Row r : sheet) {
                    if (r.getRowNum() > 0 && r.getCell(keyCol) != null && key.equals(f.formatCellValue(r.getCell(keyCol)))) {
                        action.accept(r.getCell(target) == null ? r.createCell(target) : r.getCell(target));
                        wb.write(out);
                        return out.toByteArray();
                    }
                }
            }
            throw new AssertionError("không thấy dòng " + key);
        }
    }
}
