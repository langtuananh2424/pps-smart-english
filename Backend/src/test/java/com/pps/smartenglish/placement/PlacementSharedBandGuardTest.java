package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Issue #270: không bỏ được kỹ năng khỏi bảng band chung khi đề IELTS đang xuất bản còn dùng. */
class PlacementSharedBandGuardTest extends PlacementFixtures {

    private static final String BANKS = CMS + "/placement/banks";
    private static final String SHARED = CMS + "/placement/band-rules";
    private static final String AUDIT = "select count(*) from audit_logs where target_type = 'PLACEMENT_BAND_RULES'";

    private List<Map<String, Object>> sharedBefore;

    @BeforeEach
    void emptyShared() {
        sharedBefore = jdbc.queryForList("select skill, min_percent, band from placement_band_rules");
        jdbc.update("delete from placement_band_rules");
    }

    @AfterEach
    void restoreShared() {
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        jdbc.update("delete from placement_band_rules");
        for (var r : sharedBefore) {
            jdbc.update("insert into placement_band_rules (skill, min_percent, band) values (?, ?, ?)", r.get("skill"), r.get("min_percent"), r.get("band"));
        }
    }

    @Test
    void removingASkillInUseIsRejectedAndNothingChanges() throws Exception {
        shared("READING", "GRAMMAR").andExpect(status().isOk());
        published("Đề chặn", "READING");
        String table = table();
        long audits = count(AUDIT);

        for (String[] kept : new String[][] {{"GRAMMAR"}, {}}) {
            shared(kept).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("placement_band_rules_in_use"))
                    .andExpect(jsonPath("$.error.message").value(containsString("Đề chặn")))
                    .andExpect(jsonPath("$.error.message").value(containsString("READING")));
        }
        assertEquals(table, table());
        assertEquals(audits, count(AUDIT));

        shared("READING").andExpect(status().isOk()); // GRAMMAR không đề nào dùng
        asAdmin(put(SHARED), Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 40, "band", 6))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].minPercent").value(40));
    }

    @Test
    void ownTableDraftCefrAndArchivedQuestionsDoNotBlock() throws Exception {
        shared("READING", "GRAMMAR", "LISTENING").andExpect(status().isOk());
        long own = published("Đề riêng", "READING");
        asAdmin(put(BANKS + "/" + own + "/band-rules"), Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "band", 5))))
                .andExpect(status().isOk());
        bank("Đề nháp", "IELTS", "READING");
        long cefr = bank("Đề CEFR", "CEFR", "READING");
        asAdmin(put(BANKS + "/" + cefr + "/level-rules"), Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "level", "A1"))))
                .andExpect(status().isOk());
        publish(cefr).andExpect(status().isOk());
        long archived = published("Đề lưu trữ", "LISTENING", "GRAMMAR");
        jdbc.update("update questions set archived_at = current_timestamp where bank_id = ? and skill = 'GRAMMAR'", archived);

        shared("LISTENING").andExpect(status().isOk());
    }

    @Test
    void alreadyBrokenBankDoesNotBlockOtherChanges() throws Exception {
        shared("READING", "GRAMMAR").andExpect(status().isOk());
        published("Đề hỏng", "READING");
        jdbc.update("delete from placement_band_rules where skill = 'READING'");

        shared("GRAMMAR", "LISTENING").andExpect(status().isOk());
        shared("LISTENING").andExpect(status().isOk()); // bỏ GRAMMAR, đề hỏng vì READING không liên quan
    }

    @Test
    void publishAndRemovalRacingNeverLeaveAPublishedBankWithoutATable() throws Exception {
        long bank = bank("Đề đua", "IELTS", "READING");
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                jdbc.update("update question_banks set status = 'DRAFT' where id = ?", bank);
                shared("READING").andExpect(status().isOk());
                var go = new CountDownLatch(1);
                var publish = pool.submit(() -> {
                    go.await();
                    return publish(bank).andReturn().getResponse().getStatus();
                });
                var remove = pool.submit(() -> {
                    go.await();
                    return shared().andReturn().getResponse().getStatus();
                });
                go.countDown();
                var outcome = publish.get(30, TimeUnit.SECONDS) + "/" + remove.get(30, TimeUnit.SECONDS);
                boolean published = "PUBLISHED".equals(jdbc.queryForObject("select status from question_banks where id = ?", String.class, bank));
                // publish thắng: bảng còn; xóa thắng: publish bị từ chối
                assertEquals(published ? "200/409" : "400/200", outcome);
                assertEquals(published ? 1 : 0, count("select count(*) from placement_band_rules"));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** Thay bảng chung bằng một mốc 0% cho mỗi kỹ năng. */
    private ResultActions shared(String... skills) throws Exception {
        var rules = new ArrayList<Map<String, Object>>();
        for (String skill : skills) {
            rules.add(Map.of("skill", skill, "minPercent", 0, "band", 3.0));
        }
        return asAdmin(put(SHARED), Map.of("rules", rules));
    }

    private String table() {
        return jdbc.queryForList("select skill, min_percent, band from placement_band_rules order by skill, min_percent").toString();
    }

    private long bank(String title, String kind, String... skills) throws Exception {
        long id = body(asAdmin(MockMvcRequestBuilders.post(BANKS), Map.of("title", title, "kind", kind, "timeLimitSec", 600))
                .andExpect(status().isCreated())).get("id").asLong();
        for (String skill : skills) {
            asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + id + "/questions"), Map.of("type", "CHOICE_ONE", "prompt", "Câu " + skill,
                    "skill", skill, "choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                            Map.of("label", "B", "content", "Đúng", "isCorrect", true)))).andExpect(status().isCreated());
        }
        return id;
    }

    private long published(String title, String... skills) throws Exception {
        long id = bank(title, "IELTS", skills);
        publish(id).andExpect(status().isOk());
        return id;
    }

    private ResultActions publish(long bank) throws Exception {
        return asAdmin(MockMvcRequestBuilders.post(BANKS + "/" + bank + "/publish"), null);
    }
}
