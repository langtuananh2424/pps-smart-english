package com.pps.smartenglish.ai;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Tester: GET /api/me/quota/history — BOLA qua con trỏ, giới hạn kích thước, nhãn không lộ job người khác. */
class QuotaHistoryTesterTest extends AiTestSupport {

    private static final String URL = "/api/me/quota/history";
    private static long seq = System.nanoTime() % 1_000_000_000L;

    private long entry(long userId, int delta, String reason, Long ref, String source, Long courseId) {
        long r = ref != null ? ref : ++seq;
        jdbc.update("insert into ai_quota_ledger (user_id, delta, reason, ref_id, source, course_id) values (?, ?, ?, ?, ?, ?)",
                userId, delta, reason, r, source, courseId);
        return jdbc.queryForObject("select max(id) from ai_quota_ledger where user_id = ?", Long.class, userId);
    }

    private static String cursor(String raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private long job(long userId, String kind) {
        return insert("ai_jobs", Map.of("user_id", userId, "kind", kind, "status", "DONE"));
    }

    @Test
    void forgedCursorNeverReturnsAnotherUsersEntries() throws Exception {
        var me = student(0);
        var other = student(0);
        long otherId = entry(other.id(), 77, "PURCHASE", null, "POOL", null);
        entry(me.id(), 5, "PURCHASE", null, "POOL", null);
        // Con trỏ trỏ ngay trên id của người khác, và con trỏ lớn nhất.
        for (String c : new String[] {cursor(Long.toString(otherId + 1)), cursor(Long.toString(Long.MAX_VALUE))}) {
            getJson(URL + "?cursor=" + c, me).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[*].delta", everyItem(is(5))));
        }
        // Thêm tham số userId vào query không có tác dụng.
        getJson(URL + "?userId=" + other.id(), me).andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].delta").value(5));
    }

    @Test
    void limitIsCappedAt50AndBadValuesAre400NotServerError() throws Exception {
        var me = student(0);
        for (int i = 0; i < 52; i++) {
            entry(me.id(), -1, "GRADING", null, "PERIODIC", null);
        }
        getJson(URL + "?limit=1000000", me).andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(50)))
                .andExpect(jsonPath("$.nextCursor").exists());
        getJson(URL, me).andExpect(jsonPath("$.data", hasSize(20)));
        for (String bad : new String[] {"limit=-5", "limit=0", "limit=abc", "limit=99999999999", "cursor=%25%25%25", "cursor=" + cursor("abc"),
                "cursor=" + cursor("99999999999999999999999")}) {
            getJson(URL + "?" + bad, me).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("validation_failed"))
                    .andExpect(content().string(not(containsString("Exception"))));
        }
        // Con trỏ âm/0 hợp lệ về cú pháp: trang rỗng, không lỗi.
        getJson(URL + "?cursor=" + cursor("-1"), me).andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)));
    }

    @Test
    void labelUsesOnlyOwnJobKindAndShowsCourseTitle() throws Exception {
        var me = student(0);
        var other = student(0);
        long mine = job(me.id(), "SPEAKING_GRADE");
        long theirs = job(other.id(), "WRITING_GRADE");
        long course = insert("courses", Map.of("slug", "qh-" + UUID.randomUUID(), "title", "Khóa Lịch Sử", "status", "PUBLISHED"));
        entry(me.id(), -2, "GRADING", mine, "PERIODIC", course);
        entry(me.id(), -1, "GRADING", theirs, "POOL", null); // ref_id giả trỏ job người khác
        entry(me.id(), 1, "REFUND", mine, "PERIODIC", course);
        entry(me.id(), 3, "ACTIVATION_LINK", null, "POOL", null);
        getJson(URL, me).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].label").value("Nhận từ link kích hoạt"))
                .andExpect(jsonPath("$.data[1].label").value("Hoàn lượt: chấm bài nói"))
                .andExpect(jsonPath("$.data[1].courseTitle").value("Khóa Lịch Sử"))
                .andExpect(jsonPath("$.data[2].label").value("Chấm bài"))
                .andExpect(jsonPath("$.data[3].label").value("Chấm bài nói"))
                .andExpect(jsonPath("$.data[3].source").value("PERIODIC"))
                .andExpect(content().string(not(containsString("userId"))))
                .andExpect(content().string(not(containsString("refId"))));
    }

    @Test
    void invalidTokenIsRejected() throws Exception {
        var me = student(0);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL)
                        .header("Authorization", "Bearer " + me.accessToken() + "x"))
                .andExpect(status().isUnauthorized());
    }
}
