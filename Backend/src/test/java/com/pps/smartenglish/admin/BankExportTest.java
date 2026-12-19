package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Xuất bộ câu hỏi ra Excel (PR 7c, bulk-import-spec 9): file xuất nhập lại vào cùng bộ là "Bỏ qua", sửa ô nào cập nhật câu đó. */
class BankExportTest extends ImportPackageSupport {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MARKER_COL = 99;

    private byte[] export(Account a, long bank) throws Exception {
        return send(get(CMS + "/banks/" + bank + "/export.xlsx"), a.accessToken()).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith(XLSX)))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("bo-cau-hoi-" + bank + ".xlsx")))
                .andReturn().getResponse().getContentAsByteArray();
    }

    private JsonNode previewXlsx(Account a, long bank, byte[] data) throws Exception {
        return body(previewRaw(a, bank, data, "bo.xlsx").andExpect(status().isOk()));
    }

    private ResultActions confirmExcel(Account a, long bank, JsonNode preview, String mode) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), a, m("source", "EXCEL", "mode", mode, "pkg", preview.get("pkg")));
    }

    /** Bộ đủ 11 dạng, Phần có bài đọc và audio, nhóm con của Phần, nhóm rời, ảnh lựa chọn, ảnh câu, thẻ và hướng dẫn riêng. */
    private Map<String, Object> fullPackage() {
        String audio = mediaCode("AUDIO", "READY");
        String image = mediaCode("IMAGE", "READY");
        List<Map<String, Object>> qs = new ArrayList<>(oneOfEachType());
        in("G1", qs.get(0)).put("tags", List.of("RELATIVE_CLAUSE"));
        in("G2", qs.get(2));
        in("P1", qs.get(8));
        qs.get(1).put("explanation", "Hai đáp án đúng.");
        qs.add(m("key", "IMG", "type", "CHOICE_ONE", "prompt", "Con nào là mèo?", "choices", List.of(
                m("label", "A", "content", "Con mèo", "image", m("media", image, "alt", "Một con mèo", "size", "SM"), "isCorrect", true),
                m("label", "B", "content", "Con chó", "isCorrect", false))));
        Map<String, Object> withMedia = choiceOne("MED", "Nhìn sơ đồ");
        withMedia.put("media", List.of(m("media", image, "role", "DIAGRAM", "size", "LG", "alt", "Sơ đồ")));
        qs.add(withMedia);
        Map<String, Object> withInstruction = choiceOne("INS", "Câu có hướng dẫn riêng");
        withInstruction.put("instruction", "Đọc kỹ trước khi chọn.");
        qs.add(withInstruction);
        return pkg(List.of(m("key", "P1", "title", "Part 1", "instruction", "Listen and read.", "passageHtml", "<p>Tom lives near the sea.</p>",
                        "audio", audio, "playLimit", 2)),
                List.of(m("key", "G1", "part", "P1", "title", "Questions 1-2"), m("key", "G2", "title", "Nhóm rời", "passageHtml", "<p>Bài đọc</p>")),
                qs);
    }

    @Test
    void exportedBankReimportsAsAllSkippedAndAnEditedCellUpdatesOnlyThatQuestion() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, fullPackage()).andExpect(status().isCreated());

        byte[] file = export(admin, bank);
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertEquals("Hướng dẫn", wb.getSheetAt(0).getSheetName());
            assertNotNull(wb.getSheet("Phần"));
            assertNotNull(wb.getSheet("Nhóm"));
            assertEquals(15, wb.getNumberOfSheets(), "Hướng dẫn, Phần, Nhóm và 12 dạng (D-240 thêm Đọc to từ)");
            assertTrue(wb.getSheet("Phần").isColumnHidden(MARKER_COL), "cột mã phải ẩn");
        }
        // câu thường ra cột riêng của dạng; câu có hướng dẫn riêng (không có cột) ra cột JSON
        assertEquals("A", cell(file, "K1", "Đáp án đúng"));
        assertEquals("G1", cell(file, "K1", "Nhóm"));
        assertEquals("RELATIVE_CLAUSE", cell(file, "K1", "Thẻ"));
        assertEquals("", cell(file, "K1", "Dữ liệu (JSON)"));
        assertTrue(cell(file, "IMG", "Ảnh A").matches("M\\d+\\|Một con mèo\\|SM.*"), cell(file, "IMG", "Ảnh A"));
        assertTrue(cell(file, "MED", "Media").matches("M\\d+\\|DIAGRAM\\|LG\\|Sơ đồ"), cell(file, "MED", "Media"));
        assertTrue(cell(file, "INS", "Dữ liệu (JSON)").contains("Đọc kỹ trước khi chọn."), cell(file, "INS", "Dữ liệu (JSON)"));

        JsonNode again = previewXlsx(admin, bank, file);
        assertEquals(0, again.get("invalid").asInt(), again::toString);
        assertEquals(17, again.get("total").asInt(), "1 Phần, 2 Nhóm, 14 câu: " + again);
        assertEquals(17, again.get("skipped").asInt(), again::toString);
        assertEquals(0, again.get("created").asInt());
        assertEquals(0, again.get("updated").asInt());
        assertEquals("SKIP", row(again, "K1").get("action").asText());
        assertEquals("SKIP", row(again, "P1").get("action").asText());
        confirmExcel(admin, bank, again, "ALL_OR_NOTHING").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_empty"));

        assertEquals(1, count("select count(*) from audit_logs where action = 'EXPORT_BANK' and target_type = 'QUESTION_BANK' and target_id = ?",
                String.valueOf(bank)));
        String after = jdbc.queryForObject("select after_value::text from audit_logs where action = 'EXPORT_BANK' and target_id = ?", String.class,
                String.valueOf(bank));
        assertTrue(after.contains("\"questions\": 14") || after.contains("\"questions\":14"), after);
        assertTrue(after.contains("\"keysAssigned\": 0") || after.contains("\"keysAssigned\":0"), after);

        // người soạn sửa đề câu K1 rồi nhập lại: chỉ K1 cập nhật, câu và nhóm khác bỏ qua, câu vẫn ở nhóm G1
        byte[] edited = editCell(file, "K1", "Đề", "Chọn một đáp án đúng nhất");
        JsonNode changed = previewXlsx(admin, bank, edited);
        assertEquals(0, changed.get("invalid").asInt(), changed::toString);
        assertEquals("UPDATE", row(changed, "K1").get("action").asText(), changed::toString);
        assertEquals(1, changed.get("updated").asInt(), changed::toString);
        assertEquals(16, changed.get("skipped").asInt(), changed::toString);
        long before = countRows("questions");
        JsonNode result = body(confirmExcel(admin, bank, changed, "ALL_OR_NOTHING").andExpect(status().isCreated()));
        assertEquals(1, result.get("updated").asInt(), result::toString);
        assertEquals(before, countRows("questions"));
        long k1 = questionId(bank, "K1");
        assertEquals("Chọn một đáp án đúng nhất", jdbc.queryForObject("select prompt from questions where id = ?", String.class, k1));
        assertEquals(groupId(bank, "G1"), jdbc.queryForObject("select group_id from questions where id = ?", Long.class, k1));
    }

    @Test
    void questionsAndGroupsWithoutKeysGetStableKeysOnExport() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, fullPackage()).andExpect(status().isCreated());
        long k1 = questionId(bank, "K1");
        long k2 = questionId(bank, "K2");
        long p1 = groupId(bank, "P1");
        long g2 = groupId(bank, "G2");
        // câu cũ (soạn tay, dán nhanh) chưa có khóa; K2 đang giữ đúng mã mà K1 sẽ được gán
        jdbc.update("update questions set external_key = null where bank_id = ? and external_key <> 'K2'", bank);
        jdbc.update("update questions set external_key = ? where id = ?", "Q" + k1, k2);
        jdbc.update("update question_groups set external_key = null where bank_id = ?", bank);

        byte[] file = export(admin, bank);
        assertEquals("Q" + k1 + "-2", jdbc.queryForObject("select external_key from questions where id = ?", String.class, k1));
        assertEquals("P" + p1, jdbc.queryForObject("select external_key from question_groups where id = ?", String.class, p1));
        assertEquals("G" + g2, jdbc.queryForObject("select external_key from question_groups where id = ?", String.class, g2));
        assertEquals(0, count("select count(*) from questions where bank_id = ? and external_key is null", bank));

        JsonNode again = previewXlsx(admin, bank, file);
        assertEquals(0, again.get("invalid").asInt(), again::toString);
        assertEquals(again.get("total").asInt(), again.get("skipped").asInt(), again::toString);

        // xuất lần hai không đổi khóa nào
        export(admin, bank);
        assertEquals("Q" + k1 + "-2", jdbc.queryForObject("select external_key from questions where id = ?", String.class, k1));
        List<String> after = jdbc.queryForList("select after_value::text from audit_logs where action = 'EXPORT_BANK' and target_id = ? order by id",
                String.class, String.valueOf(bank));
        assertEquals(2, after.size());
        assertTrue(after.get(0).replace(" ", "").contains("\"keysAssigned\":16"), after.get(0)); // 13 câu + P1, G1, G2
        assertTrue(after.get(1).replace(" ", "").contains("\"keysAssigned\":0"), after.get(1));
    }

    @Test
    void archivedQuestionsAndSpeakingReflexAreLeftOut() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkgOf(choiceOne("A1", "Giữ"), choiceOne("A2", "Lưu trữ"), choiceOne("A3", "Phản xạ"))).andExpect(status().isCreated());
        jdbc.update("update questions set archived_at = CURRENT_TIMESTAMP where id = ?", questionId(bank, "A2"));
        jdbc.update("update questions set type = 'SPEAKING_REFLEX' where id = ?", questionId(bank, "A3"));

        byte[] file = export(admin, bank);
        JsonNode again = previewXlsx(admin, bank, file);
        assertEquals(1, again.get("total").asInt(), again::toString);
        assertEquals("A1", again.get("rows").get(0).get("key").asText());
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            String guide = text(wb.getSheet("Hướng dẫn"));
            assertTrue(guide.contains("Không xuất 1 câu phản xạ nói"), guide);
        }
    }

    @Test
    void exportNeedsCmsRightsAndAnImportableBank() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, pkgOf(choiceOne("A1", "Một"))).andExpect(status().isCreated());
        mvc.perform(get(CMS + "/banks/" + bank + "/export.xlsx")).andExpect(status().isUnauthorized());
        var learner = login(register(newEmail(), PASSWORD).email(), PASSWORD);
        send(get(CMS + "/banks/" + bank + "/export.xlsx"), learner.accessToken()).andExpect(status().isForbidden());
        send(get(CMS + "/banks/987654321/export.xlsx"), admin.accessToken()).andExpect(status().isNotFound());
        send(get(CMS + "/banks/abc/export.xlsx"), admin.accessToken()).andExpect(status().isNotFound());
        long placement = body(call(MockMvcRequestBuilders.post(CMS + "/placement/banks"), admin, Map.of("title", "Đầu vào", "timeLimitSec", 600))).get("id").asLong();
        send(get(CMS + "/banks/" + placement + "/export.xlsx"), admin.accessToken()).andExpect(status().isBadRequest());
        // không ghi nhật ký cho lần xuất bị từ chối, không gán khóa
        assertEquals(0, count("select count(*) from audit_logs where action = 'EXPORT_BANK' and target_id in (?, ?)", String.valueOf(placement),
                "987654321"));
    }

    // ---- đọc/sửa file xuất ----

    private static String text(Sheet sheet) {
        StringBuilder out = new StringBuilder();
        DataFormatter f = new DataFormatter();
        for (Row r : sheet) {
            r.forEach(c -> out.append(f.formatCellValue(c)).append('\n'));
        }
        return out.toString();
    }

    /** Giá trị ô cột column của dòng có "Khóa câu" = key ("" nếu trống). */
    private static String cell(byte[] file, String key, String column) throws Exception {
        String[] found = new String[1];
        visit(file, key, column, c -> found[0] = c == null ? "" : new DataFormatter().formatCellValue(c));
        return found[0];
    }

    /** Đổi ô cột column của dòng có "Khóa câu" = key, ở bất kỳ sheet nào. */
    private static byte[] editCell(byte[] file, String key, String column, String value) throws Exception {
        // file xuất ghi chuỗi inline; tạo ô mới như Excel ghi lại, không sửa chồng lên ô inline
        return visit(file, key, column, c -> {
            var row = c.getRow();
            int col = c.getColumnIndex();
            row.removeCell(c);
            row.createCell(col).setCellValue(value);
        });
    }

    private static byte[] visit(byte[] file, String key, String column, java.util.function.Consumer<org.apache.poi.ss.usermodel.Cell> action)
            throws Exception {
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
