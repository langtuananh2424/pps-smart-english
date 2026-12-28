package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, issue #265: tranh chấp, rollback sạch, các đường ghi phụ và quyền của đề đầu vào đang xuất bản. */
class PlacementPublishedGuardTesterTest extends ImportPackageSupport {

    private static final int ROUNDS = 8;
    private static final String FORM = "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Price\",\"value\":\"{a}\"}]}";
    private static final String FORM2 = "{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Price\",\"value\":\"{a}\"},{\"label\":\"Day\",\"value\":\"{b}\"}]}";

    private Account admin;

    @BeforeEach
    void setUp() throws Exception {
        admin = admin();
        call(put(CMS + "/placement/band-rules"), admin, Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "band", 3.0),
                Map.of("skill", "LISTENING", "minPercent", 0, "band", 3.0)))).andExpect(status().isOk());
    }

    private long placement(String kind) throws Exception {
        return body(call(MockMvcRequestBuilders.post(CMS + "/placement/banks"), admin, Map.of("title", "Đầu vào", "timeLimitSec", 600, "kind", kind))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private long importInto(long bank, Object pkg) throws Exception {
        return body(confirmJson(admin, bank, pkg).andExpect(status().isCreated())).get("batchId").asLong();
    }

    private ResultActions publish(long bank) throws Exception {
        return call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/publish"), admin, null);
    }

    private static Map<String, Object> q(String key, String skill) {
        var q = choiceOne(key, "Câu " + key);
        q.put("skill", skill);
        return q;
    }

    private static Map<String, Object> slot(String key, String slot) {
        return m("key", key, "group", "F", "skill", "READING", "type", "GAP_FILL", "variant", "FORM", "prompt", "p",
                "payload", Map.of("slot", slot, "mode", "TYPE"), "answerKey", Map.of("accepted", List.of("x")));
    }

    private MockHttpServletRequestBuilder question(long bank, String key) {
        return delete(CMS + "/questions/" + questionId(bank, key));
    }

    private static ResultActions rejected(ResultActions r) throws Exception {
        return r.andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_published_invalid"));
    }

    /** Ảnh toàn bộ dữ liệu của đề cùng nhật ký, để so trước và sau một thao tác bị từ chối. */
    private String snapshot(long bank) {
        var out = new StringBuilder();
        for (String sql : List.of("select * from question_banks where id = ?", "select * from questions where bank_id = ? order by id",
                "select * from question_groups where bank_id = ? order by id", "select * from import_batches where bank_id = ? order by id",
                "select c.* from question_choices c join questions q on q.id = c.question_id where q.bank_id = ? order by c.id",
                "select l.* from question_media l join questions q on q.id = l.question_id where q.bank_id = ? order by l.id")) {
            out.append(jdbc.queryForList(sql, bank)).append('\n');
        }
        return out.append(jdbc.queryForList("select action, target_type, target_id from audit_logs where actor_id = ? order by id", admin.id())).toString();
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

    private int active(long bank) {
        return count("select count(*) from questions where bank_id = ? and archived_at is null", bank);
    }

    // ---- tranh chấp ----

    @Test
    void twoEditorsDeletingTheLastTwoQuestionsLeaveOne() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            long bank = placement("IELTS");
            importInto(bank, pkgOf(q("R1", "READING"), q("R2", "READING")));
            publish(bank).andExpect(status().isOk());
            var one = question(bank, "R1");
            var two = question(bank, "R2");
            var codes = parallel(List.of(() -> call(one, admin, null), () -> call(two, admin, null)));
            assertEquals(List.of(204, 409), codes.stream().sorted().toList());
            assertEquals(1, active(bank));
        }
    }

    @Test
    void deletingRacingPublishNeverPublishesAnEmptyTest() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            long bank = placement("IELTS");
            importInto(bank, pkgOf(q("R1", "READING")));
            var last = question(bank, "R1");
            var codes = parallel(List.of(() -> call(last, admin, null), () -> publish(bank)));
            boolean published = "PUBLISHED".equals(jdbc.queryForObject("select status from question_banks where id = ?", String.class, bank));
            assertEquals(published ? List.of(409, 200) : List.of(204, 400), codes);
            assertEquals(published ? 1 : 0, active(bank));
        }
    }

    @Test
    void undoRacingDeleteLeavesOneQuestion() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            long bank = placement("IELTS");
            importInto(bank, pkgOf(q("R1", "READING")));
            long batch = importInto(bank, pkgOf(q("R2", "READING")));
            publish(bank).andExpect(status().isOk());
            var first = question(bank, "R1");
            var codes = parallel(List.of(() -> call(first, admin, null), () -> call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null)));
            assertEquals(1, codes.stream().filter(c -> c == 409).count(), codes.toString());
            assertEquals(1, active(bank));
        }
    }

    // ---- rollback ----

    @Test
    void everyRejectedWriteLeavesNoTrace() throws Exception {
        long bank = placement("IELTS");
        long first = importInto(bank, pkg(List.of(), List.of(m("key", "G", "title", "Bài đọc")), List.of(in("G", q("R1", "READING")))));
        publish(bank).andExpect(status().isOk());
        long q1 = questionId(bank, "R1");
        long g = groupId(bank, "G");
        String before = snapshot(bank);

        var video = m("key", "V", "title", "Clip", "youtube", "dQw4w9WgXcQ", "videoDurationSec", 100);
        rejected(call(question(bank, "R1"), admin, null));
        rejected(call(patch(CMS + "/questions/" + q1), admin, m("skill", "GRAMMAR", "prompt", "đổi")));
        rejected(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, m("type", "CHOICE_ONE", "prompt", "mới", "skill", "LISTENING",
                "groupId", g, "choices", q("x", "LISTENING").get("choices"))));
        rejected(call(patch(CMS + "/groups/" + g), admin, m("title", "đổi", "videoYoutube", "dQw4w9WgXcQ", "videoDurationSec", 100)));
        rejected(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Clip", "videoYoutube", "dQw4w9WgXcQ")));
        rejected(confirmJson(admin, bank, pkg(List.of(), List.of(video), List.of(in("V", q("R2", "READING"))))));
        // nhập lại theo khóa: cập nhật câu cũ sang kỹ năng chưa có bảng quy đổi
        rejected(confirmJson(admin, bank, pkg(List.of(), List.of(m("key", "G", "title", "Bài đọc")), List.of(in("G", q("R1", "GRAMMAR"))))));
        rejected(call(MockMvcRequestBuilders.post(CMS + "/imports/" + first + "/undo"), admin, null));
        assertEquals(before, snapshot(bank));
        assertEquals(0, count("select count(*) from audit_logs a where a.actor_id = ? and a.action in ('DELETE', 'UNDO_IMPORT')", admin.id()));
    }

    /** Câu đã có người làm bị ẩn thay vì xóa khi hoàn tác: ẩn câu cuối cũng phải bị chặn. */
    @Test
    void undoThatWouldArchiveTheLastQuestionIsRejected() throws Exception {
        long bank = placement("IELTS");
        long batch = importInto(bank, pkgOf(q("R1", "READING")));
        publish(bank).andExpect(status().isOk());
        markUsed("student_answers", new Bank(bank, 0), questionId(bank, "R1"));
        rejected(call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null));
        assertEquals(1, active(bank));
    }

    // ---- các đường ghi khác ----

    @Test
    void movingBetweenGroupsAndPartsCannotMixSkills() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkg(List.of(), List.of(m("key", "A", "title", "Đọc"), m("key", "B", "title", "Nghe")),
                List.of(in("A", q("R1", "READING")), in("B", q("L1", "LISTENING")), q("R2", "READING"))));
        publish(bank).andExpect(status().isOk());
        long a = groupId(bank, "A");
        long b = groupId(bank, "B");
        rejected(call(patch(CMS + "/questions/" + questionId(bank, "R2")), admin, m("groupId", b)));
        rejected(call(patch(CMS + "/groups/" + b), admin, m("partId", a)));
        call(patch(CMS + "/questions/" + questionId(bank, "R2")), admin, m("groupId", a, "sortOrder", 9)).andExpect(status().isOk());
        call(patch(CMS + "/groups/" + b), admin, m("title", "Nghe 2", "sortOrder", 5)).andExpect(status().isOk());
    }

    @Test
    void layoutSlotsStayBound() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkg(List.of(), List.of(m("key", "F", "title", "Phiếu", "layout", json.readTree(FORM))), List.of(slot("A", "a"), q("R1", "READING"))));
        publish(bank).andExpect(status().isOk());
        long f = groupId(bank, "F");
        rejected(call(question(bank, "A"), admin, null));
        rejected(call(patch(CMS + "/groups/" + f), admin, m("layout", json.readTree(FORM2))));
        call(delete(CMS + "/groups/" + f), admin, null).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("in_use"));
        // thêm ô và câu của ô trong cùng một gói thì được
        importInto(bank, pkg(List.of(), List.of(m("key", "F", "title", "Phiếu", "layout", json.readTree(FORM2))), List.of(slot("A", "a"), slot("B", "b"))));
        assertEquals(3, active(bank));
    }

    @Test
    void emptyGroupAndQuestionImagesCanStillChange() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkgOf(q("R1", "READING")));
        publish(bank).andExpect(status().isOk());
        long g = body(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), admin, m("title", "Trống")).andExpect(status().isCreated())).get("id").asLong();
        call(delete(CMS + "/groups/" + g), admin, null).andExpect(status().isNoContent());
        call(put(CMS + "/questions/" + questionId(bank, "R1") + "/media"), admin, m("items", List.of())).andExpect(status().isOk());
        call(patch(CMS + "/banks/" + bank), admin, m("title", "Tên mới")).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());
    }

    @Test
    void writingAloneIsNotEnough() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkgOf(q("R1", "READING"), m("key", "W", "type", "WRITING", "prompt", "Viết",
                "payload", m("task", "Write about your day.", "requiredWords", 50))));
        publish(bank).andExpect(status().isOk());
        rejected(call(question(bank, "R1"), admin, null));
        call(question(bank, "W"), admin, null).andExpect(status().isNoContent());
    }

    // ---- bộ khác, CEFR, dữ liệu cũ ----

    @Test
    void draftPlacementAndCourseBanksAreNotChecked() throws Exception {
        long draft = placement("IELTS");
        importInto(draft, pkg(List.of(), List.of(m("key", "V", "title", "Clip", "youtube", "dQw4w9WgXcQ", "videoDurationSec", 100)),
                List.of(in("V", q("R1", "GRAMMAR")))));
        call(question(draft, "R1"), admin, null).andExpect(status().isNoContent());

        long course = bank(admin);
        long batch = importInto(course, pkgOf(choiceOne("C1", "a"), choiceOne("C2", "b")));
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + course + "/publish"), admin, null).andExpect(status().isOk());
        call(MockMvcRequestBuilders.post(CMS + "/banks/" + course + "/groups"), admin, m("title", "Clip", "videoYoutube", "dQw4w9WgXcQ")).andExpect(status().isCreated());
        call(question(course, "C1"), admin, null).andExpect(status().isNoContent());
        call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null).andExpect(status().isOk());
    }

    @Test
    void cefrNeedsALevelTableOnlyWhenOneExists() throws Exception {
        long bank = placement("CEFR");
        importInto(bank, pkgOf(q("R1", "READING")));
        publish(bank).andExpect(status().isOk());
        importInto(bank, pkgOf(q("G1", "GRAMMAR"))); // chưa có bảng: kỹ năng nào cũng được
        call(question(bank, "G1"), admin, null).andExpect(status().isNoContent());
        call(put(CMS + "/placement/banks/" + bank + "/level-rules"), admin,
                Map.of("rules", List.of(m("skill", "READING", "minPercent", 0, "level", "A1")))).andExpect(status().isOk());
        rejected(confirmJson(admin, bank, pkgOf(q("G2", "GRAMMAR")))).andExpect(jsonPath("$.error.message").value(containsString("GRAMMAR")));
        importInto(bank, pkgOf(q("R2", "READING")));
        assertEquals(2, active(bank));
    }

    /** Đề cũ đã vi phạm: bước sửa đúng chỗ thì lưu được, bước không sửa vi phạm thì báo lý do; luôn ngừng xuất bản được. */
    @Test
    void alreadyInvalidTestCanBeRepairedOrUnpublished() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkg(List.of(), List.of(m("key", "G", "title", "Clip cũ")), List.of(in("G", q("R1", "READING")))));
        publish(bank).andExpect(status().isOk());
        long g = groupId(bank, "G");
        long q1 = questionId(bank, "R1");
        jdbc.update("update question_groups set video_youtube_id = 'dQw4w9WgXcQ', video_duration_sec = 100 where id = ?", g);
        rejected(call(patch(CMS + "/questions/" + q1), admin, m("prompt", "sửa chính tả"))).andExpect(jsonPath("$.error.message").value(containsString("Clip cũ")));
        call(patch(CMS + "/groups/" + g), admin, json.readTree("{\"videoYoutube\":null}")).andExpect(status().isOk());
        call(patch(CMS + "/questions/" + q1), admin, m("prompt", "sửa chính tả")).andExpect(status().isOk());

        jdbc.update("update questions set skill = null where id = ?", q1);
        call(patch(CMS + "/questions/" + q1), admin, m("skill", "READING")).andExpect(status().isOk());
        jdbc.update("update questions set skill = null where id = ?", q1);
        call(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + bank + "/unpublish"), admin, null).andExpect(status().isOk());
        publish(bank).andExpect(status().isBadRequest());
    }

    // ---- quyền và câu lỗi ----

    @Test
    void outsidersLearnNothingAboutThePublishedTest() throws Exception {
        long bank = placement("IELTS");
        long batch = importInto(bank, pkg(List.of(), List.of(m("key", "G", "title", "Bí mật")), List.of(in("G", q("R1", "READING")))));
        publish(bank).andExpect(status().isOk());
        String before = snapshot(bank);
        var contentOnly = withRole("TEACHER");
        var student = register(newEmail(), PASSWORD);
        List<Callable<MockHttpServletRequestBuilder>> writes = List.of(() -> question(bank, "R1"), () -> MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"));
        for (var w : writes) {
            noLeak(call(w.call(), contentOnly, null), 404);
            noLeak(call(w.call(), student, null), 403);
        }
        for (var who : List.of(contentOnly, student)) {
            int code = who == student ? 403 : 404;
            noLeak(call(patch(CMS + "/questions/" + questionId(bank, "R1")), who, m("skill", "GRAMMAR")), code);
            noLeak(call(patch(CMS + "/groups/" + groupId(bank, "G")), who, m("videoYoutube", "dQw4w9WgXcQ")), code);
            noLeak(call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/groups"), who, m("title", "x", "videoYoutube", "dQw4w9WgXcQ")), code);
            noLeak(confirmJson(who, bank, pkgOf(q("R9", "GRAMMAR"))), code);
        }
        assertEquals(before, snapshot(bank));
    }

    private static void noLeak(ResultActions r, int code) throws Exception {
        String text = r.andExpect(status().is(code)).andReturn().getResponse().getContentAsString();
        assertFalse(text.contains("placement_published_invalid") || text.contains("Bí mật"), text);
    }

    @Test
    void reasonIsTranslated() throws Exception {
        long bank = placement("IELTS");
        importInto(bank, pkgOf(q("R1", "READING")));
        publish(bank).andExpect(status().isOk());
        String text = body(rejected(call(question(bank, "R1").header("Accept-Language", "vi"), admin, null))).at("/error/message").asText();
        assertTrue(text.startsWith("Đề đang xuất bản nên chưa lưu thay đổi: ") && text.endsWith(". Hãy ngừng xuất bản rồi sửa"), text);
        assertFalse(text.contains("{0}") || text.contains("publish_questions_required") || text.contains(".."), text);
    }
}
