package com.pps.smartenglish.ai;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** FR-AI-04: lịch sử lượt chỉ của chính mình, phân trang con trỏ, có trạng thái rỗng. */
class QuotaHistoryTest extends AiTestSupport {

    private static final String URL = "/api/me/quota/history";

    private void entry(long userId, int delta, String reason, long ref, String source) {
        jdbc.update("insert into ai_quota_ledger (user_id, delta, reason, ref_id, source) values (?, ?, ?, ?, ?)",
                userId, delta, reason, ref, source);
    }

    @Test
    void emptyWhenNoEntries() throws Exception {
        getJson(URL, student(0)).andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(0)))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void onlyOwnEntriesNewestFirstAndPaged() throws Exception {
        var u = student(0);
        var other = student(0);
        long base = System.nanoTime() % 1_000_000_000L;
        entry(u.id(), 10, "PURCHASE", base, "POOL");
        entry(u.id(), -2, "GRADING", base + 1, "PERIODIC");
        entry(u.id(), 2, "REFUND", base + 2, "PERIODIC");
        entry(other.id(), 50, "PURCHASE", base + 3, "POOL");

        getJson(URL, u).andExpect(jsonPath("$.data", hasSize(3))).andExpect(jsonPath("$.data[0].reason").value("REFUND"))
                .andExpect(jsonPath("$.data[0].delta").value(2)).andExpect(jsonPath("$.data[2].label").value("Mua thêm lượt"))
                .andExpect(jsonPath("$.data[2].source").value("POOL")).andExpect(jsonPath("$.data[0].at").exists());
        getJson(URL, other).andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.data[0].delta").value(50));

        var first = getJson(URL + "?limit=2", u).andExpect(jsonPath("$.data", hasSize(2)));
        String next = json.readTree(first.andReturn().getResponse().getContentAsString()).get("nextCursor").asText();
        getJson(URL + "?limit=2&cursor=" + next, u).andExpect(jsonPath("$.data", hasSize(1))).andExpect(jsonPath("$.nextCursor").doesNotExist());
        getJson(URL + "?limit=0", u).andExpect(status().isBadRequest());
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL)).andExpect(status().isUnauthorized());
    }
}
