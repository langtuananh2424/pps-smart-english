package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-252: nhập Excel cho đề đầu vào; ô media ghi tên file, giao diện gửi bảng tên file -> id đã tải lên. */
class ImportMediaFilesTest extends ImportPackageSupport {

    private JsonNode preview(Account a, long bank, byte[] data, String name, Map<String, Long> media) throws Exception {
        var req = MockMvcRequestBuilders.multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", name, null, data));
        if (media != null) {
            req.file(new MockMultipartFile("media", "blob", "application/json", json.writeValueAsBytes(media)));
        }
        return body(send(req, a.accessToken()).andExpect(status().isOk()));
    }

    private static long id(String code) {
        return Long.parseLong(code.substring(1));
    }

    private long placement(Account a) throws Exception {
        return body(call(MockMvcRequestBuilders.post(CMS + "/placement/banks"), a, Map.of("title", "Đầu vào", "timeLimitSec", 600))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private static byte[] choiceSheet(String media, String imageA) throws Exception {
        List<String> head = List.of("Khóa câu", "Đề", "Lựa chọn A", "Ảnh A", "Lựa chọn B", "Đáp án đúng", "Kỹ năng", "Media");
        List<String> row = List.of("Q1", "Nhìn hình rồi chọn", "Mèo", imageA, "Chó", "A", "READING", media);
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet("Trắc nghiệm một đáp án");
            var h = sheet.createRow(0);
            var r = sheet.createRow(1);
            for (int i = 0; i < head.size(); i++) {
                h.createCell(i).setCellValue(head.get(i));
                r.createCell(i).setCellValue(row.get(i));
            }
            h.createCell(99).setCellValue("pps:type=CHOICE_ONE;v=4");
            wb.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void excelFileNamesBecomeUploadedMediaInPlacementBank() throws Exception {
        var admin = admin();
        long bank = placement(admin);
        byte[] xlsx = choiceSheet("Hinh/So-Do.PNG|DIAGRAM|MD|Sơ đồ", "meo.jpg|Con mèo");

        JsonNode first = preview(admin, bank, xlsx, "de.xlsx", null);
        assertEquals(List.of("meo.jpg", "Hinh/So-Do.PNG"), json.convertValue(first.get("mediaFiles"), List.class));
        assertFalse(row(first, "Q1").get("valid").asBoolean(), first::toString);
        assertTrue(first.toString().contains("Hinh/So-Do.PNG"), first::toString);

        String cat = mediaCode("IMAGE", "READY");
        String chart = mediaCode("IMAGE", "READY");
        JsonNode second = preview(admin, bank, xlsx, "de.xlsx", Map.of("meo.jpg", id(cat), "Hinh/So-Do.PNG", id(chart)));
        assertEquals(0, second.get("mediaFiles").size());
        assertTrue(row(second, "Q1").get("valid").asBoolean(), second::toString);

        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "EXCEL", "mode", "ALL_OR_NOTHING", "pkg",
                second.get("pkg"))).andExpect(status().isCreated());
        long q = questionId(bank, "Q1");
        assertEquals("READING", jdbc.queryForObject("select skill from questions where id = ?", String.class, q));
        assertEquals(id(chart), jdbc.queryForObject("select asset_id from question_media where question_id = ?", Long.class, q));
        assertTrue(jdbc.queryForObject("select content_html from question_choices where question_id = ? and label = 'A'", String.class, q)
                .contains("data-asset-id=\"" + id(cat) + "\""));

        byte[] exported = send(MockMvcRequestBuilders.get(CMS + "/banks/" + bank + "/export.xlsx"), admin.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode again = preview(admin, bank, exported, "xuat.xlsx", null);
        assertEquals("SKIP", row(again, "Q1").get("action").asText(), again::toString);
    }

    @Test
    void placementTakesSharedGroupsButChecksSkill() throws Exception {
        var admin = admin();
        long bank = placement(admin);
        var ok = choiceOne("OK", "Câu đủ");
        ok.put("skill", "GRAMMAR");
        var grouped = in("G1", choiceOne("IN", "Câu trong nhóm"));
        grouped.put("skill", "LISTENING");
        var writing = m("key", "W", "type", "WRITING", "prompt", "Viết một đoạn văn", "skill", "READING");
        var pkg = pkg(List.of(), List.of(m("key", "G1", "title", "Nghe", "audio", mediaCode("AUDIO", "READY"))),
                List.of(ok, choiceOne("NOSKILL", "Thiếu kỹ năng"), grouped, writing));

        JsonNode p = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(row(p, "OK").get("valid").asBoolean(), p::toString);
        assertTrue(row(p, "G1").get("valid").asBoolean(), p::toString);
        assertTrue(row(p, "IN").get("valid").asBoolean(), p::toString);
        for (String key : List.of("NOSKILL", "W")) {
            assertFalse(row(p, key).get("valid").asBoolean(), () -> key + " " + p);
        }
        confirmJson(admin, bank, pkg).andExpect(status().isBadRequest());
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));

        confirmJson(admin, bank, pkg(List.of(), (List<?>) pkg.get("groups"), List.of(ok, grouped))).andExpect(status().isCreated());
        assertEquals("LISTENING", jdbc.queryForObject("select q.skill from questions q join question_groups g on g.id = q.group_id "
                + "where q.bank_id = ? and g.external_key = 'G1'", String.class, bank));
    }

    @Test
    void groupAudioAcceptsAFileNameOfTheRightKind() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] pkg = json.writeValueAsBytes(pkg(List.of(), List.of(m("key", "G1", "title", "Nghe", "audio", "audio/part1.mp3")),
                List.of(in("G1", choiceOne("Q1", "Nghe rồi chọn")))));
        String audio = mediaCode("AUDIO", "READY");
        JsonNode ok = preview(admin, bank, pkg, "bo.json", Map.of("audio/part1.mp3", id(audio)));
        assertEquals(audio, ok.at("/pkg/groups/0/audio").asText());
        assertTrue(row(ok, "G1").get("valid").asBoolean(), ok::toString);
        JsonNode wrong = preview(admin, bank, pkg, "bo.json", Map.of("audio/part1.mp3", id(mediaCode("IMAGE", "READY"))));
        assertFalse(row(wrong, "G1").get("valid").asBoolean(), wrong::toString);
    }
}
