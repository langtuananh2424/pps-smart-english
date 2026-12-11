package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.ApiTestBase;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** Tester PR 5 D-202: sheet và mã ẩn cũ của 6 kiểu ra đúng kiểu mới, dữ liệu và thẻ chủ đề (lưu thật qua xác nhận). */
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

    private void importAll(Account a, long bank, byte[] file) throws Exception {
        ResultActions p = send(multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", "de.xlsx", XLSX, file)), a.accessToken());
        JsonNode preview = json.readTree(p.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0, preview.get("invalid").asInt(), preview.toString());
        List<Map<String, Object>> rows = new ArrayList<>();
        preview.get("rows").forEach(r -> rows.add(Map.of("line", r.get("line").asInt(), "question", json.convertValue(r.get("question"), Map.class))));
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("source", "EXCEL", "mode", "ALL_OR_NOTHING", "rows", rows))), a.accessToken())
                .andExpect(status().isCreated());
    }

    /** "type|tags|payload|key" theo thứ tự id, so cả JSON để chắc dữ liệu đích đúng như V72 sinh. */
    private List<String> saved(long bank) {
        return jdbc.queryForList("select type || '|' || array_to_string(topic_tags, ',') || '|' || coalesce(payload->>'join', '') || '|' || coalesce(payload->>'requiredWord', '')"
                + " || '|' || coalesce(payload->>'requiredElement', '') || '|' || coalesce(answer_key::text, '') from questions where bank_id = ? order by id", String.class, bank);
    }

    @Test
    void legacySheetNamesGiveNewTypesWithTags() throws Exception {
        var a = admin();
        long bank = bank(a);
        var sheets = new LinkedHashMap<String, List<List<String>>>();
        sheets.put("Xếp khối thành câu", List.of(List.of("Các khối"), List.of("She / runs / fast")));
        sheets.put("Viết lại (từ nối)", List.of(List.of("Câu gốc", "Từ nối", "Đáp án mẫu"), List.of("It rained. We went out.", "however", "It rained. However, we went out.")));
        sheets.put("Viết lại câu theo cấu trúc", List.of(List.of("Câu gốc", "Yếu tố", "Đáp án mẫu"), List.of("They built it.", "passive", "")));
        sheets.put("Tìm và sửa lỗi", List.of(List.of("Câu", "Vị trí từ sai", "Cách sửa"), List.of("He go home .", "2", "goes")));
        sheets.put("Nhận diện cấu trúc", List.of(List.of("Câu", "Cụm"), List.of("It was built .", "1-2:PASSIVE")));
        importAll(a, bank, xlsx(sheets, Map.of()));
        var rows = saved(bank);
        assertEquals(5, rows.size(), rows.toString());
        assertEquals("ORDER|GRAMMAR|SPACE|||{\"accepted\": [\"She runs fast\"]}", rows.get(0));
        assertEquals("REWRITE|CONNECTIVE||however||{\"accepted\": [\"It rained. However, we went out.\"]}", rows.get(1));
        assertEquals("REWRITE|GRAMMAR|||PASSIVE|", rows.get(2));
        assertEquals("FIX_ERROR|GRAMMAR||||{\"position\": 1, \"corrections\": [\"goes\"]}", rows.get(3));
        assertEquals("PICK_IN_TEXT|GRAMMAR||||{\"spans\": [{\"end\": 1, \"start\": 0, \"element\": \"PASSIVE\"}]}", rows.get(4));
    }

    @Test
    void legacyHiddenMarkersGiveNewTypesWithTags() throws Exception {
        var a = admin();
        long bank = bank(a);
        var sheets = new LinkedHashMap<String, List<List<String>>>();
        sheets.put("A", List.of(List.of("Câu gốc", "Từ nối", "Đáp án mẫu"), List.of("It rained. We went out.", "however", "")));
        sheets.put("B", List.of(List.of("Câu gốc", "Yếu tố", "Đáp án mẫu"), List.of("They built it.", "PASSIVE", "")));
        sheets.put("C", List.of(List.of("Các khối"), List.of("a / b / c")));
        sheets.put("D", List.of(List.of("Câu", "Vị trí từ sai", "Cách sửa"), List.of("He go home .", "2", "goes")));
        sheets.put("E", List.of(List.of("Câu", "Cụm"), List.of("It was built .", "1-2:PASSIVE")));
        importAll(a, bank, xlsx(sheets, Map.of("A", "pps:type=CONNECTIVE_REWRITE;v=2", "B", "pps:type=GRAMMAR_REWRITE;v=2", "C", "pps:type=GRAMMAR_BUILD;v=2",
                "D", "pps:type=GRAMMAR_SPOT_FIX;v=2", "E", "pps:type=GRAMMAR_IDENTIFY;v=2")));
        var rows = saved(bank);
        assertEquals(List.of("REWRITE|CONNECTIVE", "REWRITE|GRAMMAR", "ORDER|GRAMMAR", "FIX_ERROR|GRAMMAR", "PICK_IN_TEXT|GRAMMAR"),
                rows.stream().map(r -> r.substring(0, r.indexOf('|', r.indexOf('|') + 1))).toList());
    }
}
