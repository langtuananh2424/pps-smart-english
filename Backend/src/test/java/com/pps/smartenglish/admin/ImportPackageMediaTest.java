package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** PR 7b (D-196): mã media M{id} của nhóm, ảnh lựa chọn và ảnh câu: sai dạng, không có, chưa sẵn sàng, sai loại, thiếu mô tả. */
class ImportPackageMediaTest extends ImportPackageSupport {

    private static final String FORMAT = "Mã media phải có dạng M{số}, ví dụ M42";

    private static Map<String, Object> audioGroup(String key, String audio) {
        return m("key", key, "title", "Nghe " + key, "audio", audio);
    }

    private static Map<String, Object> withChoiceImage(String key, Map<String, Object> image) {
        return m("key", key, "type", "CHOICE_ONE", "prompt", "Chọn ảnh đúng", "choices", List.of(
                m("label", "A", "content", "Con mèo", "image", image, "isCorrect", true), m("label", "B", "content", "Con chó", "isCorrect", false)));
    }

    private static Map<String, Object> withQuestionImage(String key, Map<String, Object> media) {
        Map<String, Object> q = choiceOne(key, "Nhìn hình");
        q.put("media", List.of(media));
        return q;
    }

    @Test
    void groupAudioMustBeAReadyAudioAsset() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String ready = mediaCode("AUDIO", "READY");
        String pending = mediaCode("AUDIO", "PENDING");
        String image = mediaCode("IMAGE", "READY");
        var pkg = pkg(List.of(), List.of(audioGroup("OK", ready), audioGroup("BADFMT", "audio-1"), audioGroup("NONE", "M987654321"),
                audioGroup("PEND", pending), audioGroup("KIND", image)), List.of(in("OK", choiceOne("Q1", "Nghe rồi chọn"))));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(row(preview, "OK").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "BADFMT")).contains("audio: " + FORMAT), preview::toString);
        for (String key : List.of("NONE", "PEND", "KIND")) {
            JsonNode r = row(preview, key);
            assertFalse(r.get("valid").asBoolean(), () -> key + " " + preview);
            assertTrue(messages(r).startsWith("audio: "), () -> key + " " + messages(r));
        }

        body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        assertEquals(Long.parseLong(ready.substring(1)), jdbc.queryForObject("select audio_asset_id from question_groups where id = ?",
                Long.class, groupId(bank, "OK")));
        assertEquals(1, jdbc.queryForObject("select count(*) from question_groups where bank_id = ?", Integer.class, bank));
    }

    @Test
    void choiceImagesNeedAReadyImageAndAltText() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String ready = mediaCode("IMAGE", "READY");
        String pending = mediaCode("IMAGE", "PENDING");
        String audio = mediaCode("AUDIO", "READY");
        var pkg = pkgOf(withChoiceImage("C1", m("media", ready, "alt", "Một con mèo", "size", "SM")),
                withChoiceImage("C2", m("media", "42", "alt", "x")),
                withChoiceImage("C3", m("media", "M987654321", "alt", "x")),
                withChoiceImage("C4", m("media", pending, "alt", "x")),
                withChoiceImage("C5", m("media", audio, "alt", "x")),
                withChoiceImage("C6", m("media", ready, "alt", " ")),
                withChoiceImage("C7", m("media", ready, "alt", "x", "size", "XL", "pos", "middle")));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(row(preview, "C1").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "C2")).contains("choices[0].image.media: " + FORMAT), preview::toString);
        assertTrue(messages(row(preview, "C3")).contains("Ảnh M987654321 không tồn tại hoặc chưa sẵn sàng"), preview::toString);
        assertTrue(messages(row(preview, "C4")).contains("Ảnh " + pending + " không tồn tại hoặc chưa sẵn sàng"), preview::toString);
        assertTrue(messages(row(preview, "C5")).contains("Ảnh " + audio + " không tồn tại hoặc chưa sẵn sàng"), preview::toString);
        assertTrue(messages(row(preview, "C6")).contains("choices[0].image.alt: Ảnh cần mô tả"), preview::toString);
        assertTrue(messages(row(preview, "C7")).contains("Chỉ nhận SM, MD hoặc LG"), preview::toString);
        assertTrue(messages(row(preview, "C7")).contains("Chỉ nhận center, top, bottom, left hoặc right"), preview::toString);

        body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        String html = jdbc.queryForObject("select content_html from question_choices where question_id = ? and label = 'A'", String.class,
                questionId(bank, "C1"));
        assertTrue(html.contains("data-asset-id=\"" + ready.substring(1) + "\""), html);
        assertTrue(html.contains("alt=\"Một con mèo\""), html);
        assertTrue(html.contains("Con mèo"), html);
    }

    @Test
    void questionImagesAreCheckedAndStored() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        String ready = mediaCode("IMAGE", "READY");
        String pending = mediaCode("IMAGE", "PENDING");
        var pkg = pkgOf(withQuestionImage("I1", m("media", ready, "role", "DIAGRAM", "size", "LG", "alt", "Sơ đồ")),
                withQuestionImage("I2", m("media", "MX", "role", "INLINE", "alt", "x")),
                withQuestionImage("I3", m("media", pending, "role", "INLINE", "alt", "x")),
                withQuestionImage("I4", m("media", ready, "role", "INLINE")),
                withQuestionImage("I5", m("media", ready, "role", "BANNER", "alt", "x")));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(row(preview, "I1").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "I2")).contains("media[0].media: " + FORMAT), preview::toString);
        assertTrue(messages(row(preview, "I3")).startsWith("media: "), preview::toString);
        assertTrue(messages(row(preview, "I4")).contains("media[0].alt"), preview::toString);
        assertTrue(messages(row(preview, "I5")).contains("media[0].role"), preview::toString);

        body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        long q = questionId(bank, "I1");
        assertEquals(Long.parseLong(ready.substring(1)), jdbc.queryForObject("select asset_id from question_media where question_id = ?", Long.class, q));
        assertEquals("DIAGRAM", jdbc.queryForObject("select role from question_media where question_id = ?", String.class, q));
        assertEquals(1, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));

        // nhập lại chỉ đổi ảnh: là thay đổi, cập nhật tại chỗ
        String other = mediaCode("IMAGE", "READY");
        JsonNode again = body(previewJson(admin, bank, pkgOf(withQuestionImage("I1", m("media", other, "role", "DIAGRAM", "size", "LG",
                "alt", "Sơ đồ")))).andExpect(status().isOk()));
        assertEquals("UPDATE", row(again, "I1").get("action").asText(), again::toString);
    }

    /** PR 7d: mã M{id} của link YouTube trong thư viện đặt ở cột Video thành video YouTube của nhóm, lấy độ dài đã nhập ở thư viện. */
    @Test
    void groupVideoCodeOfLibraryYoutubeLinkBecomesTheGroupYoutubeVideo() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        long user = jdbc.queryForObject("select min(id) from users", Long.class);
        String yt = "M" + insert("media_assets", m("kind", "YOUTUBE", "status", "READY", "youtube_id", "dQw4w9WgXcQ", "duration_ms", 125_500,
                "original_name", "Bài nghe YouTube", "uploaded_by", user));
        var pkg = pkg(List.of(), List.of(m("key", "YT", "title", "Xem video", "video", yt),
                        m("key", "BOTH", "title", "Hai video", "video", yt, "youtube", "https://youtu.be/aaaaaaaaaaa")),
                List.of(in("YT", choiceOne("Q1", "Xem rồi chọn"))));

        JsonNode preview = body(previewJson(admin, bank, pkg).andExpect(status().isOk()));
        assertTrue(row(preview, "YT").get("valid").asBoolean(), preview::toString);
        assertTrue(messages(row(preview, "BOTH")).contains("video: Nhóm chỉ có một video"), preview::toString);

        body(confirmJson(admin, bank, pkg, "SKIP_INVALID", null).andExpect(status().isCreated()));
        var g = jdbc.queryForMap("select video_asset_id, video_youtube_id, video_duration_sec from question_groups where id = ?",
                groupId(bank, "YT"));
        assertEquals("dQw4w9WgXcQ", g.get("video_youtube_id"));
        assertEquals(null, g.get("video_asset_id"));
        assertEquals(126, g.get("video_duration_sec"));
    }
}
