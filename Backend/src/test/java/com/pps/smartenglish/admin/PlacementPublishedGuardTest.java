package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Issue #265: đề đầu vào đang xuất bản luôn phải đạt luật xuất bản, dù soạn tay, nhập hàng loạt hay hoàn tác lô. */
class PlacementPublishedGuardTest extends ImportPackageSupport {

    private Account admin;
    private long bank;
    private long batch;

    /** Đề IELTS đang xuất bản có đúng một câu Đọc, tạo bằng một lô nhập. */
    private void published() throws Exception {
        admin = admin();
        call(put(CMS + "/placement/band-rules"), admin, Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "band", 3.0))))
                .andExpect(status().isOk());
        bank = body(call(MockMvcRequestBuilders.post(CMS + "/placement/banks"), admin, Map.of("title", "Đầu vào", "timeLimitSec", 600)).andExpect(status().isCreated()))
                .get("id").asLong();
        batch = body(confirmJson(admin, bank, pkgOf(reading("R1"))).andExpect(status().isCreated())).get("batchId").asLong();
        call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), admin, null).andExpect(status().isOk());
    }

    private static Map<String, Object> reading(String key) {
        var q = choiceOne(key, "Câu " + key);
        q.put("skill", "READING");
        return q;
    }

    private static Map<String, Object> video() {
        return m("key", "V", "title", "Clip", "youtube", "dQw4w9WgXcQ", "videoDurationSec", 100);
    }

    private long questionId() {
        return jdbc.queryForObject("select id from questions where bank_id = ? order by id limit 1", Long.class, bank);
    }

    private static void rejected(ResultActions r, String reason) throws Exception {
        r.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_published_invalid"))
                .andExpect(jsonPath("$.error.message").value(containsString(reason)));
    }

    @Test
    void lastQuestionCannotBeDeletedOrUndone() throws Exception {
        published();
        rejected(call(delete(CMS + "/questions/" + questionId()), admin, null), "1 question");
        rejected(call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null), "1 question");
        assertEquals(1, count("select count(*) from questions where bank_id = ? and archived_at is null", bank));
        assertEquals(0, count("select count(*) from import_batches where bank_id = ? and undone_at is not null", bank));
    }

    @Test
    void videoGroupIsRejectedByHandAndByImport() throws Exception {
        published();
        rejected(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Clip", "videoYoutube", "dQw4w9WgXcQ")), "Clip");
        rejected(confirmJson(admin, bank, pkg(List.of(), List.of(video()), List.of(in("V", reading("R2"))))), "Clip");
        assertEquals(0, count("select count(*) from question_groups where bank_id = ?", bank));

        long group = body(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Bài đọc")).andExpect(status().isCreated())).get("id").asLong();
        rejected(call(patch(CMS + "/groups/" + group), admin, m("videoYoutube", "dQw4w9WgXcQ")), "Bài đọc");
    }

    @Test
    void skillWithoutBandTableIsRejected() throws Exception {
        published();
        rejected(call(patch(CMS + "/questions/" + questionId()), admin, m("skill", "GRAMMAR")), "GRAMMAR");
        assertEquals("READING", jdbc.queryForObject("select skill from questions where id = ?", String.class, questionId()));
    }

    /** Câu mất kỹ năng (dữ liệu cũ) phải báo lỗi rõ, không 500. */
    @Test
    void questionWithoutSkillIsReported() throws Exception {
        published();
        jdbc.update("update questions set skill = null where bank_id = ?", bank);
        rejected(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Bài đọc")), "skill");
    }

    /** Cả lô chỉ kiểm khi ghi xong: phiếu có ô trống và câu của nó vào cùng một gói thì được. */
    @Test
    void validEditsStillWorkAndUnpublishingLiftsTheCheck() throws Exception {
        published();
        var form = m("key", "F", "title", "Phiếu", "layout", json.readTree("{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Price\",\"value\":\"{a}\"}]}"));
        var slot = m("key", "A", "group", "F", "skill", "READING", "type", "GAP_FILL", "variant", "FORM", "prompt", "p",
                "payload", Map.of("slot", "a", "mode", "TYPE"), "answerKey", Map.of("accepted", List.of("x")));
        confirmJson(admin, bank, pkg(List.of(), List.of(form), List.of(slot))).andExpect(status().isCreated());
        call(patch(CMS + "/questions/" + questionId()), admin, m("prompt", "Sửa lỗi chính tả")).andExpect(status().isOk());
        call(delete(CMS + "/questions/" + questionId()), admin, null).andExpect(status().isNoContent());

        call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/unpublish"), admin, null).andExpect(status().isOk());
        call(delete(CMS + "/questions/" + questionId()), admin, null).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from questions where bank_id = ?", bank));
    }
}
