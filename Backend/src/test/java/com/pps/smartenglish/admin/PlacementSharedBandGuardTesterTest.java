package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ThreadSqlCounter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester, issue #270: tranh chấp với bảng band chung, thứ tự khóa, câu báo lỗi và số truy vấn. */
@TestPropertySource(properties = ThreadSqlCounter.PROPERTY)
class PlacementSharedBandGuardTesterTest extends ImportPackageSupport {

    private static final int ROUNDS = 12;
    private static final String SHARED = CMS + "/placement/band-rules";
    private static final String BANKS = CMS + "/placement/banks";

    @Autowired PlatformTransactionManager transactions;

    private Account admin;
    private List<Map<String, Object>> sharedBefore;

    @BeforeEach
    void setUp() throws Exception {
        admin = admin();
        sharedBefore = jdbc.queryForList("select skill, min_percent, band from placement_band_rules");
        jdbc.update("delete from placement_band_rules");
    }

    @AfterEach
    void restoreShared() {
        draftLeftoverPlacementBanks();
        jdbc.update("delete from placement_band_rules");
        for (var r : sharedBefore) {
            jdbc.update("insert into placement_band_rules (skill, min_percent, band) values (?, ?, ?)", r.get("skill"), r.get("min_percent"), r.get("band"));
        }
    }

    // ---- tranh chấp hai bên ----

    @Test
    void addingAQuestionRacingRemoval() throws Exception {
        long bank = published("Đề đua thêm");
        for (int i = 0; i < ROUNDS; i++) {
            jdbc.update("update questions set archived_at = current_timestamp where bank_id = ? and skill = 'GRAMMAR'", bank);
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            oneSideWins(201, () -> addGrammar(bank), () -> shared("READING"));
        }
    }

    @Test
    void changingAQuestionsSkillRacingRemoval() throws Exception {
        long bank = published("Đề đua sửa");
        long question = questionId(bank, "R1");
        for (int i = 0; i < ROUNDS; i++) {
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            call(patch(CMS + "/questions/" + question), admin, m("skill", "READING")).andExpect(status().isOk());
            oneSideWins(200, () -> call(patch(CMS + "/questions/" + question), admin, m("skill", "GRAMMAR")), () -> shared("READING"));
        }
    }

    @Test
    void importRacingRemoval() throws Exception {
        long bank = published("Đề đua nhập");
        for (int i = 0; i < ROUNDS; i++) {
            jdbc.update("update questions set archived_at = current_timestamp where bank_id = ? and skill = 'GRAMMAR'", bank);
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            var pkg = pkgOf(q("G" + i, "GRAMMAR"));
            oneSideWins(201, () -> confirmJson(admin, bank, pkg), () -> shared("READING"));
        }
    }

    /** Hoàn tác đưa câu về kỹ năng cũ, đúng kỹ năng đang bị bỏ khỏi bảng chung. */
    @Test
    void undoRestoringASkillRacingRemoval() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            long bank = published("Đề đua hoàn tác", "GRAMMAR");
            long batch = body(confirmJson(admin, bank, pkgOf(q("R1", "READING"))).andExpect(status().isCreated())).get("batchId").asLong();
            assertEquals("READING", jdbc.queryForObject("select skill from questions where bank_id = ?", String.class, bank));
            oneSideWins(200, () -> call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null), () -> shared("READING"));
            draftLeftoverPlacementBanks();
        }
    }

    @Test
    void clearingTheOwnTableRacingRemoval() throws Exception {
        long bank = published("Đề đua bảng riêng");
        for (int i = 0; i < ROUNDS; i++) {
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            own(bank, "READING").andExpect(status().isOk());
            oneSideWins(200, () -> own(bank), () -> shared("GRAMMAR"));
        }
    }

    /** Không trông vào may rủi: lần bỏ kỹ năng chưa commit thì thao tác soạn đề phải đợi rồi thấy bảng mới. */
    @Test
    void editsWaitForAnUncommittedRemoval() throws Exception {
        long bank = published("Đề đợi");
        long question = questionId(bank, "R1");
        shared("READING", "GRAMMAR").andExpect(status().isOk());
        long owned = published("Đề đợi bảng riêng", "GRAMMAR");
        own(owned, "GRAMMAR").andExpect(status().isOk());
        long reimported = published("Đề đợi hoàn tác", "GRAMMAR");
        long batch = body(confirmJson(admin, reimported, pkgOf(q("R1", "READING"))).andExpect(status().isCreated())).get("batchId").asLong();
        List<Callable<ResultActions>> edits = List.of(() -> addGrammar(bank),
                () -> call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null),
                () -> own(owned),
                () -> call(patch(CMS + "/questions/" + question), admin, m("skill", "GRAMMAR")),
                () -> confirmJson(admin, bank, pkgOf(q("G", "GRAMMAR"))));
        try (var pool = Executors.newSingleThreadExecutor()) {
            for (var edit : edits) {
                shared("READING", "GRAMMAR").andExpect(status().isOk());
                var job = new TransactionTemplate(transactions).execute(tx -> {
                    jdbc.queryForList("select id from placement_config where id = 1 for update");
                    jdbc.update("delete from placement_band_rules where skill = 'GRAMMAR'");
                    var running = pool.submit(edit);
                    assertThrows(TimeoutException.class, () -> running.get(700, TimeUnit.MILLISECONDS));
                    return running;
                });
                job.get(30, TimeUnit.SECONDS).andExpect(status().isConflict())
                        .andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
                assertNoPublishedBankWithoutTable();
            }
        }
    }

    // ---- thứ tự khóa ----

    /** Mọi đường chạm khóa config chạy cùng lúc trên hai đề: không 500 (deadlock bị PostgreSQL hủy thành 500), không treo. */
    @Test
    void everyConfigLockPathTogetherNeverDeadlocks() throws Exception {
        shared("READING", "GRAMMAR").andExpect(status().isOk());
        long a = published("Đề A");
        long b = published("Đề B");
        long course = newBank(admin).course();
        long group = body(call(MockMvcRequestBuilders.post(CMS + "/banks/" + a + "/groups"), admin, m("title", "Nhóm")).andExpect(status().isCreated())).get("id").asLong();
        for (int i = 0; i < ROUNDS; i++) {
            shared("READING", "GRAMMAR").andExpect(status().isOk());
            own(a, "READING").andExpect(status().isOk());
            long batch = body(confirmJson(admin, b, pkgOf(q("U" + i, "READING"))).andExpect(status().isCreated())).get("batchId").asLong();
            String title = "Nhóm " + i;
            var codes = parallel(List.of(
                    () -> shared("READING"),
                    () -> addGrammar(a),
                    () -> call(patch(CMS + "/groups/" + group), admin, m("title", title)),
                    () -> call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null),
                    () -> own(a),
                    () -> call(put(CMS + "/placement/level-courses"), admin, Map.of("courses", List.of(m("level", "A1", "courseId", course)))),
                    () -> call(MockMvcRequestBuilders.post(BANKS + "/" + b + "/publish"), admin, null),
                    () -> call(put(CMS + "/placement/config"), admin, m("maxRetakes", 3))));
            assertTrue(codes.stream().allMatch(c -> c < 500), codes.toString());
            // các thao tác không phụ thuộc kỹ năng GRAMMAR luôn thành công
            assertEquals(List.of(200, 200, 200, 200, 200, 200), codes.subList(2, 8), codes.toString());
            assertNoPublishedBankWithoutTable();
            jdbc.update("update questions set archived_at = current_timestamp where bank_id = ? and skill = 'GRAMMAR'", a);
        }
        jdbc.update("delete from placement_level_courses");
        jdbc.update("update placement_config set max_retakes = null");
    }

    // ---- câu báo lỗi ----

    @Test
    void messageFollowsTheLanguageAndKeepsOddTitlesIntact() throws Exception {
        shared("READING").andExpect(status().isOk());
        for (String title : List.of("Đề {0} của 'A' {1}", "It's {", "}{ ''x'' {2,number}", "<b>\"C\"</b> & $1 \\")) {
            published(title);
            assertEquals("The published test “" + title + "” uses the shared table for skill READING. Set its own table or unpublish it", message(null));
            assertEquals(message(null), message("en-US,en;q=0.9"));
            assertEquals("Đề “" + title + "” đang xuất bản dùng bảng chung cho kỹ năng READING. Hãy đặt bảng riêng hoặc ngừng xuất bản đề", message("vi"));
            draftLeftoverPlacementBanks();
        }
    }

    private String message(String language) throws Exception {
        var req = put(SHARED);
        if (language != null) {
            req.header("Accept-Language", language);
        }
        return body(call(req, admin, Map.of("rules", List.of())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_band_rules_in_use"))).at("/error/message").asText();
    }

    // ---- số truy vấn ----

    @Test
    void queryCountDoesNotGrowWithPublishedBanks() throws Exception {
        published("Đề 1");
        long one = removalQueries();
        for (int i = 2; i <= 8; i++) {
            own(published("Đề " + i), "READING").andExpect(status().isOk());
        }
        assertEquals(one, removalQueries());
    }

    private long removalQueries() throws Exception {
        shared("READING", "GRAMMAR").andExpect(status().isOk());
        ThreadSqlCounter.reset();
        shared("READING").andExpect(status().isOk());
        return ThreadSqlCounter.count();
    }

    // ---- hàm phụ ----

    /** Hai thao tác loại trừ nhau: đúng một bên thành công, bên kia 409. */
    private void oneSideWins(int ok, Callable<ResultActions> edit, Callable<ResultActions> removal) throws Exception {
        var codes = parallel(List.of(edit, removal));
        assertTrue(codes.equals(List.of(ok, 409)) || codes.equals(List.of(409, 200)), codes.toString());
        assertNoPublishedBankWithoutTable();
    }

    private void assertNoPublishedBankWithoutTable() {
        assertEquals(List.of(), jdbc.queryForList("""
                select distinct b.title, q.skill from question_banks b join questions q on q.bank_id = b.id and q.archived_at is null
                where b.purpose = 'PLACEMENT' and b.status = 'PUBLISHED' and q.skill not in ('WRITING', 'SPEAKING')
                  and not exists (select 1 from placement_band_rules s where s.skill = q.skill)
                  and not exists (select 1 from placement_bank_band_rules o where o.bank_id = b.id and o.skill = q.skill)"""));
    }

    private List<Integer> parallel(List<Callable<ResultActions>> calls) throws Exception {
        var barrier = new CyclicBarrier(calls.size());
        try (var pool = Executors.newFixedThreadPool(calls.size())) {
            List<Future<Integer>> jobs = new ArrayList<>();
            for (var c : calls) {
                jobs.add(pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return c.call().andReturn().getResponse().getStatus();
                }));
            }
            List<Integer> codes = new ArrayList<>();
            for (var j : jobs) {
                codes.add(j.get(60, TimeUnit.SECONDS));
            }
            return codes;
        }
    }

    private static List<Map<String, Object>> rules(String... skills) {
        return Arrays.stream(skills).map(s -> m("skill", s, "minPercent", 0, "band", 3.0)).toList();
    }

    private ResultActions shared(String... skills) throws Exception {
        return call(put(SHARED), admin, Map.of("rules", rules(skills)));
    }

    private ResultActions own(long bank, String... skills) throws Exception {
        return call(put(BANKS + "/" + bank + "/band-rules"), admin, Map.of("rules", rules(skills)));
    }

    private static Map<String, Object> q(String key, String skill) {
        var q = choiceOne(key, "Câu " + key);
        q.put("skill", skill);
        return q;
    }

    private ResultActions addGrammar(long bank) throws Exception {
        var question = q("x", "GRAMMAR");
        question.remove("key");
        return call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, question);
    }

    private long published(String title) throws Exception {
        return published(title, "READING");
    }

    /** Đề IELTS đang xuất bản có một câu khóa R1. */
    private long published(String title, String skill) throws Exception {
        if (count("select count(*) from placement_band_rules where skill = ?", skill) == 0) {
            shared(skill).andExpect(status().isOk());
        }
        long bank = body(call(MockMvcRequestBuilders.post(BANKS), admin, m("title", title, "timeLimitSec", 600)).andExpect(status().isCreated())).get("id").asLong();
        confirmJson(admin, bank, pkgOf(q("R1", skill))).andExpect(status().isCreated());
        call(MockMvcRequestBuilders.post(BANKS + "/" + bank + "/publish"), admin, null).andExpect(status().isOk());
        return bank;
    }
}
