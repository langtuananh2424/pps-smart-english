package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;

/** Tester D-204: sheet và mã ẩn của mẫu cũ bị bỏ qua hoặc từ chối, không lỗi 500. */
class D202ImportTesterTest extends ApiTestBase {

    private static final String CMS = "/api/admin/cms";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), "Password123!");
    }

    private long bank(Account a) throws Exception {
        long c = insert("courses", Map.of("slug", "d202-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "L", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "T", "is_free_trial", true, "status", "PUBLISHED"));
        var r = send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/topics/" + t + "/banks").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", "Bộ", "isTrial", false))), a.accessToken()).andExpect(status().isCreated());
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private static byte[] xlsx(Map<String, List<List<String>>> sheets, Map<String, String> markers) throws Exception {
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            sheets.forEach((name, rows) -> {
                var sheet = wb.createSheet(name);
                for (int r = 0; r < rows.size(); r++) {
                    var row = sheet.createRow(r);
                    for (int c = 0; c < rows.get(r).size(); c++) {
                        row.createCell(c).setCellValue(rows.get(r).get(c));
                    }
                }
                if (markers.containsKey(name)) {
                    sheet.getRow(0).createCell(99).setCellValue(markers.get(name));
                }
            });
            wb.write(out);
            return out.toByteArray();
        }
    }

    private JsonNode previewStatus(Account a, byte[] file, long bank, int status) throws Exception {
        var res = send(multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", "de.xlsx", XLSX, file)), a.accessToken())
                .andReturn().getResponse();
        assertEquals(status, res.getStatus(), res.getContentAsString());
        return json.readTree(res.getContentAsString());
    }

    /** Mẫu cũ (D-204): sheet chỉ có tên cũ không còn nhận (không còn dòng nào để nhập), không lỗi 500. */
    @Test
    void legacySheetNamesAreSkipped() throws Exception {
        var a = admin();
        long bank = bank(a);
        var sheets = new LinkedHashMap<String, List<List<String>>>();
        sheets.put("Xếp khối thành câu", List.of(List.of("Các khối"), List.of("She / runs / fast")));
        sheets.put("Viết lại (từ nối)", List.of(List.of("Câu gốc", "Từ nối", "Đáp án mẫu"), List.of("It rained. We went out.", "however", "")));
        sheets.put("Tìm và sửa lỗi", List.of(List.of("Câu", "Vị trí từ sai", "Cách sửa"), List.of("He go home .", "2", "goes")));
        var body = previewStatus(a, xlsx(sheets, Map.of()), bank, 400);
        assertEquals("import_empty", body.at("/error/code").asText());
        org.junit.jupiter.api.Assertions.assertTrue(body.at("/error/message").asText().contains("download the new template"), body.toString());
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    /** Mã cũ trong ô ẩn (GRAMMAR_BUILD...) bị báo lỗi từng dòng, không nhập câu nào. */
    @Test
    void legacyHiddenMarkersAreRejectedPerRow() throws Exception {
        var a = admin();
        long bank = bank(a);
        var sheets = new LinkedHashMap<String, List<List<String>>>();
        sheets.put("A", List.of(List.of("Câu gốc", "Từ nối", "Đáp án mẫu"), List.of("It rained. We went out.", "however", "")));
        sheets.put("C", List.of(List.of("Các khối"), List.of("a / b / c")));
        sheets.put("D", List.of(List.of("Câu", "Vị trí từ sai", "Cách sửa"), List.of("He go home .", "2", "goes")));
        var body = previewStatus(a, xlsx(sheets, Map.of("A", "pps:type=CONNECTIVE_REWRITE;v=2", "C", "pps:type=GRAMMAR_BUILD;v=2",
                "D", "pps:type=GRAMMAR_SPOT_FIX;v=2")), bank, 200);
        assertEquals(3, body.get("invalid").asInt(), body.toString());
        assertEquals(0, body.get("valid").asInt());
    }
}
