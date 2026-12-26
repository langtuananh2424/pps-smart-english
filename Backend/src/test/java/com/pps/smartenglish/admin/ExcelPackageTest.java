package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Excel định dạng mới (PR 7c): sheet Phần, Nhóm, khóa câu, cột Biến thể/Thẻ/Media/Ảnh, cột JSON; xác nhận gửi lại cả gói. */
class ExcelPackageTest extends ImportPackageSupport {

    private JsonNode previewXlsx(Account a, long bank, byte[] data) throws Exception {
        return body(previewRaw(a, bank, data, "bo.xlsx").andExpect(status().isOk()));
    }

    private ResultActions confirmExcel(Account a, long bank, JsonNode pkg, String mode, List<String> skip) throws Exception {
        var body = m("source", "EXCEL", "mode", mode, "pkg", pkg);
        if (skip != null) {
            body.put("skip", skip);
        }
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), a, body);
    }

    private static void sheet(XSSFWorkbook wb, String name, String marker, List<String> header, List<List<String>> rows) {
        var sheet = wb.createSheet(name);
        var head = sheet.createRow(0);
        for (int i = 0; i < header.size(); i++) {
            head.createCell(i).setCellValue(header.get(i));
        }
        head.createCell(99).setCellValue(marker);
        for (int r = 0; r < rows.size(); r++) {
            var row = sheet.createRow(r + 1);
            for (int i = 0; i < rows.get(r).size(); i++) {
                if (!rows.get(r).get(i).isEmpty()) {
                    row.createCell(i).setCellValue(rows.get(r).get(i));
                }
            }
        }
    }

    private static byte[] bytes(XSSFWorkbook wb) throws Exception {
        try (wb; var out = new ByteArrayOutputStream()) {
            wb.write(out);
            return out.toByteArray();
        }
    }

    /** Dòng xem trước theo sheet và số dòng (dòng lỗi không có khóa). */
    private static JsonNode at(JsonNode preview, String sheet, int line) {
        for (JsonNode r : preview.get("rows")) {
            if (sheet.equals(r.path("sheet").asText()) && r.path("line").asInt() == line) {
                return r;
            }
        }
        throw new AssertionError("không có dòng " + sheet + ":" + line + " trong " + preview);
    }

    @Test
    void downloadedTemplateCreatesItsPartGroupAndSamplesThenReimportsAsSkipped() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] file = send(get(CMS + "/import/templates.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode preview = previewXlsx(admin, bank, file);
        assertEquals(0, preview.get("invalid").asInt(), preview::toString);
        assertEquals("PART", row(preview, "P1").get("kind").asText());
        assertEquals("GROUP", row(preview, "G1").get("kind").asText());
        assertEquals("Phần", row(preview, "P1").get("sheet").asText());
        assertEquals("parts[0]", row(preview, "P1").get("ref").asText(), "gói Excel tham chiếu theo vị trí như JSON");
        assertTrue(preview.get("pkg").get("questions").size() >= 22, "2–3 ví dụ mỗi dạng");

        confirmExcel(admin, bank, preview.get("pkg"), "ALL_OR_NOTHING", null).andExpect(status().isCreated());
        long g1 = groupId(bank, "G1");
        assertEquals(groupId(bank, "P1"), jdbc.queryForObject("select part_id from question_groups where id = ?", Long.class, g1));
        assertEquals(g1, jdbc.queryForObject("select group_id from questions where id = ?", Long.class, questionId(bank, "VD-CHOICE_ONE-1")));
        assertEquals(1, count("select count(*) from import_batches where bank_id = ? and source = 'EXCEL'", bank));

        JsonNode again = previewXlsx(admin, bank, file);
        assertEquals(0, again.get("created").asInt(), again::toString);
        assertEquals(0, again.get("updated").asInt(), again::toString);
        assertEquals(again.get("total").asInt(), again.get("skipped").asInt(), again::toString);

        // xuất bộ vừa nhập: mọi câu ví dụ ra lại đúng cột riêng của dạng (không cần cột JSON) và nhập lại vẫn là bỏ qua
        byte[] exported = send(get(CMS + "/banks/" + bank + "/export.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String audit = jdbc.queryForObject("select after_value::text from audit_logs where action = 'EXPORT_BANK' and target_id = ?", String.class,
                String.valueOf(bank)).replace(" ", "");
        assertTrue(audit.contains("\"jsonRows\":0") && audit.contains("\"unverified\":0"), audit);
        JsonNode third = previewXlsx(admin, bank, exported);
        assertEquals(0, third.get("invalid").asInt(), third::toString);
        assertEquals(again.get("total").asInt(), third.get("skipped").asInt(), third::toString);
    }

    @Test
    void handWrittenSheetsCarryImagesMediaTagsJsonAndPerRowErrors() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String image = mediaCode("IMAGE", "READY");
        var wb = new XSSFWorkbook();
        sheet(wb, "Phần", "pps:sheet=PARTS;v=4", List.of("Khóa", "Tên", "Bài đọc"), List.of(List.of("P1", "Part A", "<p>Bài đọc</p>")));
        sheet(wb, "Nhóm", "pps:sheet=GROUPS;v=4", List.of("Khóa", "Phần", "Tên"),
                List.of(List.of("G1", "P1", "Nhóm 1"), List.of("", "P1", "Nhóm thiếu khóa")));
        sheet(wb, "Trắc nghiệm", "pps:type=CHOICE_ONE;v=4",
                List.of("Khóa câu", "Nhóm", "Thứ tự", "Đề", "Lựa chọn A", "Ảnh A", "Lựa chọn B", "Đáp án đúng", "Thẻ", "Media"), List.of(
                        List.of("C1", "G1", "1", "Con nào là mèo?", "Con mèo", image + "|Một con mèo|SM", "Con chó", "A", "RELATIVE_CLAUSE",
                                image + "|DIAGRAM|LG|Sơ đồ"),
                        List.of("C2", "", "abc", "Thứ tự sai", "a", "", "b", "A", "", ""),
                        List.of("C3", "", "", "Ảnh thiếu mô tả", "", image, "b", "A", "", ""),
                        List.of("C4", "GX", "", "Nhóm không có", "a", "", "b", "A", "", ""),
                        List.of("C5", "", "", "Media sai", "a", "", "b", "A", "", "ảnh-1")));
        sheet(wb, "Điền", "pps:type=GAP_FILL;v=4", List.of("Khóa câu", "Đề", "Dữ liệu (JSON)"), List.of(
                List.of("J1", "Điền vào chỗ trống", "{\"payload\":{\"text\":\"I {1} home.\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]},"
                        + "\"answerKey\":{\"gaps\":{\"1\":{\"accepted\":[\"am\"]}}}}"),
                List.of("J2", "JSON hỏng", "{"),
                List.of("J3", "Trường lạ", "{\"foo\":1}"),
                List.of("J4", "Điền thêm", "{\"payload\":{\"text\":\"We {1} here.\",\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\"}]},"
                        + "\"answerKey\":{\"gaps\":{\"1\":{\"accepted\":[\"are\"]}}}}")));

        JsonNode preview = previewXlsx(admin, bank, bytes(wb));
        assertTrue(row(preview, "C1").get("valid").asBoolean(), preview::toString);
        assertEquals("Trắc nghiệm", row(preview, "C1").get("sheet").asText());
        assertEquals(2, row(preview, "C1").get("line").asInt());
        assertTrue(messages(at(preview, "Nhóm", 3)).contains("Khóa: not_blank"), preview::toString);
        assertTrue(messages(row(preview, "C2")).contains("Thứ tự: import_integer_min"), preview::toString);
        assertTrue(messages(row(preview, "C3")).contains("Ảnh A: import_image_needs_alt"), preview::toString);
        assertFalse(row(preview, "C4").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "C5")).contains("import_media_code"), preview::toString);
        assertTrue(row(preview, "J1").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "J2")).contains("import_data_invalid"), preview::toString);
        assertTrue(messages(row(preview, "J3")).contains("Dữ liệu (JSON): import_data_unknown_field"), preview::toString);
        assertEquals(7, preview.get("invalid").asInt(), "nhóm thiếu khóa, C2–C5, J2, J3: " + preview);

        confirmExcel(admin, bank, preview.get("pkg"), "ALL_OR_NOTHING", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_has_errors"));
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));

        // bỏ qua dòng lỗi và cả J4 người dùng bỏ chọn ở bước xem trước
        String j4 = row(preview, "J4").get("ref").asText();
        JsonNode result = body(confirmExcel(admin, bank, preview.get("pkg"), "SKIP_INVALID", List.of(j4)).andExpect(status().isCreated()));
        assertEquals(2, result.get("created").asInt(), result::toString);
        assertEquals(0, count("select count(*) from questions where bank_id = ? and external_key = 'J4'", bank));

        long c1 = questionId(bank, "C1");
        assertEquals(groupId(bank, "G1"), jdbc.queryForObject("select group_id from questions where id = ?", Long.class, c1));
        String html = jdbc.queryForObject("select content_html from question_choices where question_id = ? and label = 'A'", String.class, c1);
        assertTrue(html.contains("data-asset-id=\"" + image.substring(1) + "\"") && html.contains("alt=\"Một con mèo\""), html);
        assertEquals("DIAGRAM", jdbc.queryForObject("select role from question_media where question_id = ?", String.class, c1));
        assertEquals(1, count("select count(*) from question_grammar_tags t join grammar_elements g on g.id = t.grammar_element_id "
                + "where t.question_id = ? and g.code = 'RELATIVE_CLAUSE'", c1));
        assertEquals("I {1} home.", jdbc.queryForObject("select payload->>'text' from questions where id = ?", String.class, questionId(bank, "J1")));
    }

    @Test
    void confirmChecksTheExcelPackageAgainLikeJson() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long other = bank(admin);
        confirmJson(admin, other, pkg(List.of(), List.of(m("key", "GO", "title", "Nhóm bộ khác")), List.of())).andExpect(status().isCreated());
        // gói sửa tay ở bước xác nhận: câu trỏ nhóm của bộ khác theo khóa thì không thấy nhóm, không nhập lệch bộ
        var forged = json.valueToTree(pkg(List.of(), List.of(), List.of(in("GO", choiceOne("F1", "Giả")))));
        confirmExcel(admin, bank, (JsonNode) forged, "ALL_OR_NOTHING", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("import_has_errors"));
        // gửi cả gói lẫn rows là sai
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "EXCEL", "mode", "ALL_OR_NOTHING", "pkg", forged, "rows", List.of()))
                .andExpect(status().isBadRequest());
        // Excel không bắt khóa câu: câu không khóa vẫn nhập được (tạo mới mỗi lần)
        var noKey = json.valueToTree(pkg(List.of(), List.of(), List.of(m("type", "CHOICE_ONE", "prompt", "Không khóa", "choices", List.of(
                m("label", "A", "content", "a", "isCorrect", true), m("label", "B", "content", "b", "isCorrect", false))))));
        confirmExcel(admin, bank, (JsonNode) noKey, "ALL_OR_NOTHING", null).andExpect(status().isCreated());
        assertEquals(0, count("select count(*) from questions where bank_id = ? and external_key = 'F1'", bank));
        assertEquals(1, count("select count(*) from questions where bank_id = ? and external_key is null", bank));
    }
}
