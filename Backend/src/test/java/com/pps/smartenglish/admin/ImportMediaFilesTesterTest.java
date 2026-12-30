package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester D-252: bảng media xấu, ô media dễ nhầm, Word, và nhập vào đề đầu vào đang xuất bản. */
class ImportMediaFilesTesterTest extends ImportPackageSupport {

    private ResultActions preview(Account a, long bank, byte[] data, String name, String media) throws Exception {
        var req = MockMvcRequestBuilders.multipart(CMS + "/banks/" + bank + "/imports/preview").file(new MockMultipartFile("file", name, null, data));
        if (media != null) {
            req.file(new MockMultipartFile("media", "blob", "application/json", media.getBytes(StandardCharsets.UTF_8)));
        }
        return a == null ? mvc.perform(req) : send(req, a.accessToken());
    }

    private static Map<String, Object> audioGroup(String audio) {
        return m("key", "G1", "title", "Nghe", "audio", audio);
    }

    private byte[] audioPkg(String audio) throws Exception {
        return json.writeValueAsBytes(pkg(List.of(), List.of(audioGroup(audio)), List.of(in("G1", choiceOne("Q1", "Nghe rồi chọn")))));
    }

    private long placement(Account a) throws Exception {
        return body(call(MockMvcRequestBuilders.post(CMS + "/placement/banks"), a, Map.of("title", "Đầu vào", "timeLimitSec", 600))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private ResultActions publish(Account a, long bank) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), a, null);
    }

    private void readingBands(Account a) throws Exception {
        call(MockMvcRequestBuilders.put(CMS + "/placement/band-rules"), a, Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "band", 3.0))))
                .andExpect(status().isOk());
    }

    private static Map<String, Object> skill(String skill, Map<String, Object> q) {
        q.put("skill", skill);
        return q;
    }

    private static Map<String, Object> writing(String key) {
        return m("key", key, "type", "WRITING", "prompt", "Viết", "payload", m("task", "Write about your day.", "requiredWords", 50));
    }

    // ---- bảng media ----

    @ParameterizedTest
    @ValueSource(strings = {"[]", "\"x\"", "5", "{", "{\"audio/part1.mp3\":\"abc\"}", "{\"audio/part1.mp3\":{}}", "{\"audio/part1.mp3\":[1]}",
            "{\"audio/part1.mp3\":99999999999999999999}"})
    void malformedMediaMapIsABadRequest(String media) throws Exception {
        var admin = admin();
        preview(admin, bank(admin), audioPkg("audio/part1.mp3"), "bo.json", media).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "-1", "0", "987654321", "9223372036854775807"})
    void unusableIdsAreRowErrors(String id) throws Exception {
        var admin = admin();
        long bank = bank(admin);
        JsonNode p = body(preview(admin, bank, audioPkg("audio/part1.mp3"), "bo.json", "{\"audio/part1.mp3\":" + id + "}").andExpect(status().isOk()));
        assertFalse(row(p, "G1").get("valid").asBoolean(), p::toString);
        assertTrue(messages(row(p, "G1")).contains("audio"), p::toString);
        assertEquals("null".equals(id) ? 1 : 0, p.get("mediaFiles").size(), p::toString);
    }

    @Test
    void notReadyMediaIsARowError() throws Exception {
        var admin = admin();
        String id = mediaCode("AUDIO", "PENDING").substring(1);
        JsonNode p = body(preview(admin, bank(admin), audioPkg("a.mp3"), "bo.json", "{\"a.mp3\":" + id + "}").andExpect(status().isOk()));
        assertFalse(row(p, "G1").get("valid").asBoolean(), p::toString);
    }

    @Test
    void hugeMapAndLongCellsStayFast() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        var map = new java.util.LinkedHashMap<String, Long>();
        for (int i = 0; i < 50_000; i++) {
            map.put("f" + i + ".mp3", (long) i);
        }
        byte[] evil = audioPkg("a.".repeat(90_000) + "!");
        assertTimeout(Duration.ofSeconds(15), () -> preview(admin, bank, evil, "bo.json", json.writeValueAsString(map)).andExpect(status().isOk()));
        byte[] slashes = audioPkg(":/".repeat(90_000) + "!");
        assertTimeout(Duration.ofSeconds(15), () -> preview(admin, bank, slashes, "bo.json", null).andExpect(status().isOk()));
    }

    /** Ô nào là mã, tên file, hay sai dạng: mediaFiles chỉ chứa tên file. */
    @ParameterizedTest
    @CsvSource({"m42,0,import_media_code", "M42x,0,import_media_code", "https://x.vn/a.mp3,0,import_media_code", "M42.mp3,1,import_media_file",
            "..\\media\\a.mp3,1,import_media_file", "Bài 1.nghe.MP3,1,import_media_file", "file://c/a.mp3,0,import_media_code"})
    void cellsAreSplitIntoCodesAndFiles(String cell, int files, String code) throws Exception {
        var admin = admin();
        JsonNode p = body(preview(admin, bank(admin), audioPkg(cell), "bo.json", null).andExpect(status().isOk()));
        assertEquals(files, p.get("mediaFiles").size(), p::toString);
        assertTrue(messages(row(p, "G1")).contains(code), p::toString);
    }

    @Test
    void confirmDoesNotAcceptUnresolvedFileNames() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        confirmJson(admin, bank, json.readTree(audioPkg("a.mp3"))).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from question_groups where bank_id = ?", bank));
    }

    // ---- quyền ----

    @Test
    void placementImportNeedsRights() throws Exception {
        var admin = admin();
        long bank = placement(admin);
        byte[] pkg = json.writeValueAsBytes(pkgOf(skill("READING", choiceOne("Q1", "Câu"))));
        preview(null, bank, pkg, "bo.json", "{}").andExpect(status().isUnauthorized());
        var student = withRole("STUDENT");
        preview(student, bank, pkg, "bo.json", "{}").andExpect(status().isForbidden());
        confirmJson(student, bank, json.readTree(pkg)).andExpect(status().isForbidden());
        send(MockMvcRequestBuilders.get(CMS + "/banks/" + bank + "/export.xlsx"), student.accessToken()).andExpect(status().isForbidden());
        var teacher = withRole("TEACHER"); // có cms.content nhưng đề thi cần cms.manage: coi như không có bộ này
        preview(teacher, bank, pkg, "bo.json", "{}").andExpect(status().isNotFound());
        confirmJson(teacher, bank, json.readTree(pkg)).andExpect(status().isNotFound());
        send(MockMvcRequestBuilders.get(CMS + "/banks/" + bank + "/export.xlsx"), teacher.accessToken()).andExpect(status().isNotFound());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }

    // ---- Word ----

    @Test
    void wordCellsTakeFileNames() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] template = send(MockMvcRequestBuilders.get(CMS + "/import/templates.docx").param("type", "CHOICE_ONE"), admin.accessToken())
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        byte[] docx;
        try (var doc = new XWPFDocument(new ByteArrayInputStream(template)); var out = new ByteArrayOutputStream()) {
            XWPFTable table = doc.getTables().stream().filter(t -> column(t, "Media") >= 0 && column(t, "Ảnh A") >= 0).findFirst().orElseThrow();
            set(table, "Media", "Hinh/So-Do.PNG|DIAGRAM|MD|Sơ đồ");
            set(table, "Ảnh A", "meo.jpg|Con mèo");
            doc.write(out);
            docx = out.toByteArray();
        }
        JsonNode first = body(preview(admin, bank, docx, "de.docx", null).andExpect(status().isOk()));
        assertEquals(List.of("meo.jpg", "Hinh/So-Do.PNG"), json.convertValue(first.get("mediaFiles"), List.class), first::toString);
        String map = json.writeValueAsString(Map.of("meo.jpg", Long.parseLong(mediaCode("IMAGE", "READY").substring(1)), "Hinh/So-Do.PNG",
                Long.parseLong(mediaCode("IMAGE", "READY").substring(1))));
        JsonNode second = body(preview(admin, bank, docx, "de.docx", map).andExpect(status().isOk()));
        assertEquals(0, second.get("mediaFiles").size());
        assertEquals(0, second.get("invalid").asInt(), second::toString);
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/imports"), admin, m("source", "WORD", "mode", "ALL_OR_NOTHING", "pkg",
                second.get("pkg"))).andExpect(status().isCreated());
        assertEquals(1, count("select count(*) from question_media qm join questions q on q.id = qm.question_id where q.bank_id = ?", bank));
    }

    private static int column(XWPFTable t, String name) {
        var cells = t.getRow(0).getTableCells();
        for (int i = 0; i < cells.size(); i++) {
            if (name.equals(cells.get(i).getText().strip())) {
                return i;
            }
        }
        return -1;
    }

    private static void set(XWPFTable t, String column, String value) {
        var cell = t.getRow(1).getCell(column(t, column));
        XWPFParagraph p = cell.getParagraphs().get(0);
        while (!p.getRuns().isEmpty()) {
            p.removeRun(0);
        }
        p.createRun().setText(value);
    }

    // ---- đề đầu vào ----

    /** Nhập lại gói cũ không đổi: câu Viết phải là Bỏ qua và giữ kỹ năng do hệ thống đặt (D-262). */
    @Test
    void reimportingAPlacementWritingQuestionKeepsItsSkill() throws Exception {
        var admin = admin();
        readingBands(admin);
        long bank = placement(admin);
        var pkg = pkgOf(writing("W1"), skill("READING", choiceOne("R1", "Câu đọc")));
        confirmJson(admin, bank, pkg).andExpect(status().isCreated());
        assertEquals("WRITING", skillOf(bank, "W1"));

        JsonNode again = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertEquals("SKIP", row(again, "W1").get("action").asText(), again::toString);
    }

    @Test
    void updatingAPlacementWritingQuestionKeepsItsSkillAndTheBankPublishable() throws Exception {
        var admin = admin();
        readingBands(admin);
        long bank = placement(admin);
        confirmJson(admin, bank, pkgOf(writing("W1"), skill("READING", choiceOne("R1", "Câu đọc")))).andExpect(status().isCreated());
        var edited = writing("W1");
        edited.put("prompt", "Viết lại đề");
        confirmJson(admin, bank, pkgOf(edited)).andExpect(status().isCreated());
        assertEquals("WRITING", skillOf(bank, "W1"));
        publish(admin, bank).andExpect(status().isOk());
    }

    private String skillOf(long bank, String key) {
        return jdbc.queryForObject("select skill from questions where bank_id = ? and external_key = ?", String.class, bank, key);
    }

    @Test
    void draftPlacementWithBadGroupsIsStoppedAtPublish() throws Exception {
        var admin = admin();
        readingBands(admin);
        long video = placement(admin);
        confirmJson(admin, video, pkg(List.of(), List.of(m("key", "G1", "title", "Video", "youtube", "dQw4w9WgXcQ", "videoDurationSec", 100)),
                List.of(in("G1", skill("READING", choiceOne("Q1", "Câu")))))).andExpect(status().isCreated());
        publish(admin, video).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.detailCodes.groups").value("placement_group_unsupported"));

        long mixed = placement(admin);
        confirmJson(admin, mixed, pkg(List.of(m("key", "P1", "title", "Phần 1")), List.of(m("key", "G1", "part", "P1", "title", "A")),
                List.of(in("G1", skill("READING", choiceOne("Q1", "Câu"))), in("P1", writing("W1"))))).andExpect(status().isCreated());
        publish(admin, mixed).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.detailCodes.groups").value("placement_part_mixed_skills"));
    }

    /** Đề đang xuất bản: nhập và soạn tay phải cho cùng kết quả với nội dung mà lúc xuất bản bị chặn. */
    @Test
    void importIntoAPublishedPlacementIsNoLooserThanManualAuthoring() throws Exception {
        var admin = admin();
        readingBands(admin);
        long bank = placement(admin);
        confirmJson(admin, bank, pkgOf(skill("READING", choiceOne("R1", "Câu đọc")))).andExpect(status().isCreated());
        publish(admin, bank).andExpect(status().isOk());

        int manual = call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Video tay", "videoYoutube", "dQw4w9WgXcQ"))
                .andReturn().getResponse().getStatus();
        int imported = confirmJson(admin, bank, pkg(List.of(), List.of(m("key", "G1", "title", "Video", "youtube", "dQw4w9WgXcQ", "videoDurationSec", 100)),
                List.of(in("G1", skill("READING", choiceOne("Q1", "Câu")))))).andReturn().getResponse().getStatus();
        assertEquals(manual, imported);
    }

    @Test
    void undoRemovesOnlyWhatTheBatchCreatedInAPlacement() throws Exception {
        var admin = admin();
        long bank = placement(admin);
        confirmJson(admin, bank, pkgOf(skill("READING", choiceOne("R1", "Cũ")))).andExpect(status().isCreated());
        var second = pkg(List.of(), List.of(m("key", "G1", "title", "Bài đọc", "passageHtml", "<p>x</p>")),
                List.of(skill("GRAMMAR", choiceOne("R1", "Mới")), in("G1", skill("READING", choiceOne("R2", "Câu nhóm")))));
        long batch = body(confirmJson(admin, bank, second).andExpect(status().isCreated())).get("batchId").asLong();

        call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null).andExpect(status().isOk());

        assertEquals(List.of("Cũ"), jdbc.queryForList("select prompt from questions where bank_id = ?", String.class, bank));
        assertEquals("READING", skillOf(bank, "R1"));
        assertEquals(0, count("select count(*) from question_groups where bank_id = ?", bank));
    }
}
