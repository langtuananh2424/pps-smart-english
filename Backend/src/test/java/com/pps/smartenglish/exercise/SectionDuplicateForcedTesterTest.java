package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Tester (FR-LMS-06, D-232, FR-EX-10): bộ Nghe ép trong phần được nhân bản làm được sau khi xuất bản, độc lập với bộ gốc. */
class SectionDuplicateForcedTesterTest extends ListeningTestSupport {

    private long one(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void forcedListeningWorksOnThePublishedCopyWithItsOwnRuleAndAttempts() throws Exception {
        var admin = withRole("ADMIN");
        var w = world("LOCKED", null);
        put("/api/admin/cms/banks/" + w.bank() + "/forced-listening", admin, Map.of("hintEveryN", 1, "wrongThreshold", 1,
                "groupThresholds", List.of(Map.of("groupId", w.g1(), "passPct", 100), Map.of("groupId", w.g2(), "passPct", 50)))).andExpect(status().isOk());
        long section = insert("topic_sections", Map.of("topic_id", w.topic(), "title", "Nghe"));
        jdbc.update("update question_banks set section_id = ? where id = ?", section, w.bank());
        var res = json.readTree(postJson("/api/admin/cms/topics/" + w.topic() + "/sections/" + section + "/duplicate", admin, Map.of("version", 0))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long copy = res.at("/sections/1/items/0/id").asLong();

        var u = student(0);
        getJson("/api/banks/" + copy, u).andExpect(status().isNotFound());
        postJson("/api/banks/" + copy + "/attempts", u, Map.of()).andExpect(status().isNotFound());
        postJson("/api/admin/cms/banks/" + copy + "/publish", admin, Map.of()).andExpect(status().is2xxSuccessful());

        // cùng nội dung, mọi id là của bản sao
        long[] q = new long[4];
        long[] right = new long[4];
        long[] wrong = new long[4];
        for (int i = 0; i < 4; i++) {
            q[i] = one("select id from questions where bank_id = ? and prompt = ?", copy, "Câu " + i);
            right[i] = one("select id from question_choices where question_id = ? and is_correct", q[i]);
            wrong[i] = one("select id from question_choices where question_id = ? and not is_correct", q[i]);
        }
        var c = new World(w.course(), w.topic(), copy, one("select id from question_groups where bank_id = ? and title = 'Part 1'", copy),
                one("select id from question_groups where bank_id = ? and title = 'Part 2'", copy), q, right, wrong);

        var f = submit(u, c, true, false, true, false).get("forced");
        assertFalse(f.get("passed").asBoolean(), "part 1 cần 100%");
        assertEquals(2, f.get("hardQuestions").size(), "luật gợi ý của bộ gốc được chép");
        assertTrue(submit(u, c, true, true, true, false).at("/forced/passed").asBoolean(), "part 2 chỉ cần 50%");

        // phát audio chạy với nhóm mới, nhóm của bộ gốc thì không
        long open = startAttempt(u, c);
        play(u, open, c.g1()).andExpect(status().is2xxSuccessful());
        play(u, open, w.g1()).andExpect(status().is4xxClientError());
        assertEquals(0, count("select count(*) from student_exercise_attempts where bank_id = ?", w.bank()));

        // đổi luật bản sao không đổi luật bản gốc
        put("/api/admin/cms/banks/" + copy + "/forced-listening", admin, Map.of("hintEveryN", 5, "wrongThreshold", 5)).andExpect(status().isOk());
        assertEquals(1, count("select hint_every_n from forced_listening_rules where bank_id = ? and assignment_id is null", w.bank()));
        assertEquals(5, count("select hint_every_n from forced_listening_rules where bank_id = ? and assignment_id is null", copy));
    }
}
