package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, issue #268 (D-267): quyền, tranh chấp, rollback, chấm theo phần và lịch sử với bảng band riêng của đề. */
@Import(MutableClockConfig.class)
class PlacementBankBandTesterTest extends PlacementLiveFixtures {

    private static final int ROUNDS = 8;
    private static final String BANKS = CMS + "/placement/banks/";
    private static final String AUDIT = "select count(*) from audit_logs where target_type = 'PLACEMENT_BANK_BAND_RULES' and target_id = ?";

    private List<Map<String, Object>> sharedBefore;

    @BeforeEach
    void rememberShared() {
        sharedBefore = jdbc.queryForList("select skill, min_percent, band from placement_band_rules");
    }

    @AfterEach
    void restoreShared() {
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        jdbc.update("delete from placement_band_rules");
        for (var r : sharedBefore) {
            jdbc.update("insert into placement_band_rules (skill, min_percent, band) values (?, ?, ?)", r.get("skill"), r.get("min_percent"), r.get("band"));
        }
    }

    private static String url(Object bank) {
        return BANKS + bank + "/band-rules";
    }

    private static Map<String, Object> rule(String skill, int percent, double band) {
        return Map.of("skill", skill, "minPercent", percent, "band", band);
    }

    private ResultActions replace(long bank, Object... rules) throws Exception {
        return asAdmin(put(url(bank)), Map.of("rules", List.of(rules)));
    }

    private void shared(Object... rules) throws Exception {
        asAdmin(put(CMS + "/placement/band-rules"), Map.of("rules", List.of(rules))).andExpect(status().isOk());
    }

    private ResultActions publish(long bank, String action) throws Exception {
        return asAdmin(MockMvcRequestBuilders.post(BANKS + bank + "/" + action), null);
    }

    private long create(String path, Object body) throws Exception {
        return body(asAdmin(MockMvcRequestBuilders.post(CMS + path), body).andExpect(status().isCreated())).get("id").asLong();
    }

    private String bankStatus(long bank) {
        return jdbc.queryForObject("select status from question_banks where id = ?", String.class, bank);
    }

    private String table(long bank) {
        return jdbc.queryForObject("select coalesce(string_agg(skill || min_percent || '=' || band, ',' order by skill, min_percent), '')"
                + " from placement_bank_band_rules where bank_id = ?", String.class, bank);
    }

    private Account withPermission(String permission) throws Exception {
        String code = "T_" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("insert into roles (code, name) values (?, ?)", code, code);
        jdbc.update("insert into role_permissions (role_id, permission_id) select r.id, p.id from roles r, permissions p where r.code = ? and p.code = ?",
                code, permission);
        return withRole(code);
    }

    private JsonNode skills(long attempt) throws Exception {
        return json.readTree(jdbc.queryForObject("select skill_results::text from placement_attempts where id = ?", String.class, attempt));
    }

    private double overall(long attempt) {
        return jdbc.queryForObject("select overall_band from placement_attempts where id = ?", Double.class, attempt);
    }

    // ---- quyền và đường dẫn ----

    @Test
    void onlyCmsManageReadsAndWritesTheTable() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 5)).andExpect(status().isOk());
        String body = json.writeValueAsString(Map.of("rules", List.of(rule("READING", 0, 9))));

        mvc.perform(get(url(bank))).andExpect(status().isUnauthorized());
        mvc.perform(put(url(bank)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        for (var who : List.of(register(newEmail(), PASSWORD), withPermission("cms.content"), withPermission("placement.grade"), withRole("TEACHER"))) {
            send(get(url(bank)), who.accessToken()).andExpect(status().isForbidden());
            send(put(url(bank)).contentType(MediaType.APPLICATION_JSON).content(body), who.accessToken()).andExpect(status().isForbidden());
        }
        assertEquals("READING0=5.0", table(bank));

        var manager = withPermission("cms.manage");
        send(get(url(bank)), manager.accessToken()).andExpect(status().isOk());
        send(put(url(bank)).contentType(MediaType.APPLICATION_JSON).content(body), manager.accessToken()).andExpect(status().isOk());
        assertEquals("READING0=9.0", table(bank));
    }

    @Test
    void courseBankAndStrangeIdsAreNotFound() throws Exception {
        long c = create("/courses", Map.of("slug", "d267-" + UUID.randomUUID(), "title", "Khóa", "targetType", "IELTS"));
        long level = create("/courses/" + c + "/levels", Map.of("code", "L1", "title", "Cấp"));
        long topic = create("/levels/" + level + "/topics", Map.of("title", "Unit"));
        long course = create("/topics/" + topic + "/banks", Map.of("title", "Thi khóa", "mode", "EXAM"));
        for (Object id : List.of(course, "abc", "-1", "0", "1.5", "99999999999999999999")) {
            asAdmin(get(url(id)), null).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
            asAdmin(put(url(id)), Map.of("rules", List.of(rule("READING", 0, 5)))).andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("bank_not_found"));
        }
        assertEquals("", table(course));
        assertEquals(0, count(AUDIT, String.valueOf(course)));
    }

    @Test
    void malformedBodiesAreRejectedWithoutServerError() throws Exception {
        long bank = publishedBank();
        for (String body : List.of("{\"rules\":[null]}", "{\"rules\":null}", "[]", "{\"rules\":[{}]}", "",
                "{\"rules\":[{\"skill\":\"READING\",\"minPercent\":0,\"band\":1e-30}]}",
                "{\"rules\":[{\"skill\":\"READING\",\"minPercent\":0,\"band\":1e400}]}",
                "{\"rules\":[{\"skill\":\"READING\",\"minPercent\":\"x\",\"band\":5}]}")) {
            send(put(url(bank)).contentType(MediaType.APPLICATION_JSON).content(body), admin.accessToken()).andExpect(status().isBadRequest());
        }
        assertEquals("", table(bank));
        // biên hợp lệ, và trường bankId gửi thêm không chuyển bảng sang đề khác
        send(put(url(bank)).contentType(MediaType.APPLICATION_JSON).content("{\"bankId\":1,\"rules\":[{\"bankId\":1,\"skill\":\"READING\",\"minPercent\":0,\"band\":0},"
                + "{\"skill\":\"READING\",\"minPercent\":100,\"band\":9.00}]}"), admin.accessToken()).andExpect(status().isOk());
        assertEquals("READING0=0.0,READING100=9.0", table(bank));
    }

    // ---- tranh chấp ----

    @Test
    void parallelReplacesNeverMixAndAuditStaysChained() throws Exception {
        long bank = publishedBank();
        for (int i = 0; i < ROUNDS; i++) {
            int before = count(AUDIT, String.valueOf(bank));
            var codes = parallel(List.of(
                    () -> code(replace(bank, rule("READING", 0, 1), rule("READING", 50, 2))),
                    () -> code(replace(bank, rule("READING", 0, 3), rule("READING", 60, 4), rule("GRAMMAR", 0, 5)))));
            assertEquals(List.of(200, 200), codes);
            assertTrue(List.of("READING0=1.0,READING50=2.0", "GRAMMAR0=5.0,READING0=3.0,READING60=4.0").contains(table(bank)), table(bank));
            assertEquals(before + 2, count(AUDIT, String.valueOf(bank)));
        }
        // before của mỗi dòng nhật ký đúng bằng after của dòng liền trước: không lần ghi nào đọc dữ liệu cũ
        var rows = jdbc.queryForList("select before_value::text b, after_value::text a from audit_logs where target_type = 'PLACEMENT_BANK_BAND_RULES'"
                + " and target_id = ? order by id", String.valueOf(bank));
        for (int i = 1; i < rows.size(); i++) {
            assertEquals(json.readTree((String) rows.get(i - 1).get("a")), json.readTree((String) rows.get(i).get("b")));
        }
    }

    @Test
    void clearingRacingPublishNeverPublishesWithoutATable() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 5)).andExpect(status().isOk()); // có bảng riêng thì mới bỏ được bảng chung (#270)
        shared();
        for (int i = 0; i < ROUNDS; i++) {
            publish(bank, "unpublish").andExpect(status().isOk());
            replace(bank, rule("READING", 0, 5)).andExpect(status().isOk());
            var codes = parallel(List.<Callable<Integer>>of(() -> code(replace(bank)), () -> code(publish(bank, "publish"))));
            boolean published = "PUBLISHED".equals(bankStatus(bank));
            assertEquals(published ? List.of(409, 200) : List.of(200, 400), codes);
            assertEquals(published ? "READING0=5.0" : "", table(bank));
        }
    }

    @Test
    void clearingRacingUnpublishEndsConsistent() throws Exception {
        long bank = publishedBank();
        for (int i = 0; i < ROUNDS; i++) {
            shared(rule("READING", 0, 4));
            publish(bank, "publish").andExpect(status().isOk());
            replace(bank, rule("READING", 0, 5)).andExpect(status().isOk());
            shared();
            var codes = parallel(List.<Callable<Integer>>of(() -> code(replace(bank)), () -> code(publish(bank, "unpublish"))));
            assertEquals(200, codes.get(1));
            assertEquals("DRAFT", bankStatus(bank));
            assertEquals(codes.get(0) == 200 ? "" : "READING0=5.0", table(bank), codes.toString());
            assertTrue(codes.get(0) == 200 || codes.get(0) == 409, codes.toString());
        }
    }

    // ---- 409 và ràng buộc đề đang xuất bản ----

    @Test
    void rejectedReplaceLeavesRowsAuditAndBankUntouched() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 5), rule("READING", 70, 7)).andExpect(status().isOk());
        shared();
        String all = "select * from placement_bank_band_rules where bank_id = ? order by id";
        var rows = jdbc.queryForList(all, bank);
        var row = jdbc.queryForList("select * from question_banks where id = ?", bank);
        int audits = count("select count(*) from audit_logs where actor_id = ?", admin.id());
        for (var bad : List.of(List.of(), List.of(rule("LISTENING", 0, 5)))) {
            asAdmin(put(url(bank)), Map.of("rules", bad)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
        }
        assertEquals(rows, jdbc.queryForList(all, bank));
        assertEquals(row, jdbc.queryForList("select * from question_banks where id = ?", bank));
        assertEquals(audits, count("select count(*) from audit_logs where actor_id = ?", admin.id()));
    }

    /** Ghép với #265: thêm câu kỹ năng mới vào đề đang xuất bản chỉ cần bảng riêng của đề. */
    @Test
    void addingASkillToAPublishedBankAcceptsItsOwnTable() throws Exception {
        long bank = publishedBank();
        Map<String, Object> grammar = Map.of("type", "CHOICE_ONE", "prompt", "Ngữ pháp", "skill", "GRAMMAR", "choices",
                List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false), Map.of("label", "B", "content", "Đúng", "isCorrect", true)));
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), grammar).andExpect(status().isConflict());
        replace(bank, rule("GRAMMAR", 0, 5)).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), grammar).andExpect(status().isCreated());
        replace(bank).andExpect(status().isConflict());
    }

    // ---- chấm ----

    /** Ca thi: phần tự chấm dùng bảng riêng, chốt lúc nộp phần; band tổng gộp Viết, Nói giáo viên chấm. */
    @Test
    void steppedAttemptUsesOwnTableAndKeepsItWhenGradedLater() throws Exception {
        var e = fullBank(); // bảng chung: Đọc, Nghe 100% = 7.0
        replace(e.bank(), rule("LISTENING", 0, 5)).andExpect(status().isOk());
        var t = guest(e);
        walkTo(t, e, "");
        assertEquals(5.0, skills(t.id()).at("/LISTENING/band").asDouble());
        assertEquals(7.0, skills(t.id()).at("/READING/band").asDouble());

        replace(e.bank(), rule("LISTENING", 0, 9), rule("READING", 0, 9)).andExpect(status().isOk());
        grade(t, "WRITING", 6);
        grade(t, "SPEAKING", 6);
        assertEquals(5.0, skills(t.id()).at("/LISTENING/band").asDouble());
        assertEquals(7.0, skills(t.id()).at("/READING/band").asDouble());
        assertEquals(6.0, overall(t.id())); // (5 + 7 + 6 + 6) / 4
    }

    /** Lượt hết giờ được nộp từ nháp cũng đi qua bảng riêng. */
    @Test
    void overdueAttemptIsScoredWithOwnTable() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 6)).andExpect(status().isOk());
        var started = startGuest(bank);
        clock.set(clock.instant().plus(Duration.ofHours(1)));
        mvc.perform(get(PL + "/" + started.get("attemptId").asLong()).header(TOKEN, started.get("guestToken").asText())).andExpect(status().isOk());
        assertEquals(6.0, skills(started.get("attemptId").asLong()).at("/READING/band").asDouble());
        assertEquals(6.0, overall(started.get("attemptId").asLong()));
    }

    /** Sửa đáp án hay bảng của đề đang xuất bản: bài đầu vào đã nộp không đổi, bài mới dùng đáp án và bảng mới. */
    @Test
    void changingAnswersOrTableNeverTouchesSubmittedAttempts() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 2), rule("READING", 100, 8)).andExpect(status().isOk());
        long question = jdbc.queryForObject("select id from questions where bank_id = ?", Long.class, bank);
        long old = submitB(bank, question);
        String before = jdbc.queryForObject("select row_to_json(a)::text from placement_attempts a where id = ?", String.class, old);

        asAdmin(patch(CMS + "/questions/" + question), Map.of("choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", true),
                Map.of("label", "B", "content", "Đúng", "isCorrect", false)))).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.post("/api/admin/questions/" + question + "/regrade"),
                Map.of("answerVersion", jdbc.queryForObject("select answer_version from questions where id = ?", Integer.class, question)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("no_submissions"));
        replace(bank, rule("READING", 0, 1), rule("READING", 100, 9)).andExpect(status().isOk());

        assertEquals(8.0, overall(old));
        assertEquals(before, jdbc.queryForObject("select row_to_json(a)::text from placement_attempts a where id = ?", String.class, old));
        assertEquals(1.0, overall(submitB(bank, question)));
    }

    private long submitB(long bank, long question) throws Exception {
        var started = startGuest(bank);
        long id = started.get("attemptId").asLong();
        mvc.perform(MockMvcRequestBuilders.post(PL + "/" + id + "/submit").header(TOKEN, started.get("guestToken").asText())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(right(question)))).andExpect(status().isOk());
        return id;
    }

    // ---- bảng chung và xóa đề ----

    @Test
    void sharedTableAndOwnTableDoNotOverwriteEachOther() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 6)).andExpect(status().isOk());
        shared(rule("READING", 0, 2));
        assertEquals("READING0=6.0", table(bank));
        asAdmin(get(CMS + "/placement/band-rules"), null).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].band").value(2.0));
    }

    @Test
    void bankWithAttemptsKeepsItsTableWhenDeleteIsBlocked() throws Exception {
        long bank = publishedBank();
        replace(bank, rule("READING", 0, 6)).andExpect(status().isOk());
        startGuest(bank);
        publish(bank, "unpublish").andExpect(status().isOk());
        asAdmin(delete(CMS + "/banks/" + bank), null).andExpect(status().isConflict());
        assertEquals("READING0=6.0", table(bank));
    }
}
