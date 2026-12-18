package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.catalog.service.SectionContentCopier;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-LMS-06 (D-232): nhân bản một phần kèm nội dung. Bản sao độc lập với bản gốc và ở dạng nháp. */
class SectionDuplicateTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired TransactionTemplate tx;
    @Autowired DataSource dataSource;

    private Account admin;
    private long course;
    private long level;
    private long topic;

    @BeforeEach
    void setUp() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
        course = insert("courses", Map.of("slug", "dup-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED", "target_type", "IELTS"));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = newTopic(true);
    }

    // ---- dữ liệu mẫu ----

    private long newTopic(boolean free) {
        return insert("topics", Map.of("level_id", level, "title", "Unit", "is_free_trial", free, "status", "PUBLISHED"));
    }

    private long lesson(long topicId, String title, int order, String status) {
        return insert("lessons", Map.of("topic_id", topicId, "type", "VOCABULARY", "title", title, "status", status,
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60, "sort_order", order));
    }

    private long bank(long topicId, String title, Long lessonId) {
        var cols = new HashMap<String, Object>(Map.of("topic_id", topicId, "title", title, "is_trial", false,
                "status", "PUBLISHED", "mode", "PRACTICE"));
        if (lessonId != null) {
            cols.put("lesson_id", lessonId);
        }
        return insert("question_banks", cols);
    }

    private long asset(String kind) {
        var cols = new HashMap<String, Object>(Map.of("kind", kind, "status", "READY", "storage_key", "media/" + UUID.randomUUID(),
                "mime", "IMAGE".equals(kind) ? "image/webp" : "audio/mpeg", "size_bytes", 1000L, "uploaded_by", admin.id()));
        cols.put("IMAGE".equals(kind) ? "width" : "duration_ms", 40);
        return insert("media_assets", cols);
    }

    private long choiceQuestion(long bank, int order, String prompt) {
        long q = question(bank, "CHOICE_ONE", order, prompt, "{}", "{}");
        insert("question_choices", Map.of("question_id", q, "label", "A", "content", "Sai", "is_correct", false));
        insert("question_choices", Map.of("question_id", q, "label", "B", "content", "Đúng", "is_correct", true, "content_html", "<b>Đúng</b>"));
        return q;
    }

    private static Map<String, Object> ref(String kind, long id) {
        return Map.of("kind", kind, "id", id);
    }

    private static Map<String, Object> sec(String title, List<Map<String, Object>> items) {
        var m = new HashMap<String, Object>();
        m.put("title", title);
        m.put("items", items);
        return m;
    }

    private ResultActions save(long topicId, int version, List<Map<String, Object>> sections, List<Map<String, Object>> unsectioned) throws Exception {
        return send(MockMvcRequestBuilders.put(CMS + "/topics/" + topicId + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version", version, "sections", sections, "unsectioned", unsectioned))), admin.accessToken());
    }

    private ResultActions dup(long topicId, long sectionId, Integer version) throws Exception {
        return dup(topicId, sectionId, version, admin.accessToken());
    }

    private ResultActions dup(long topicId, long sectionId, Integer version, String token) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("version", version);
        return send(MockMvcRequestBuilders.post(CMS + "/topics/" + topicId + "/sections/" + sectionId + "/duplicate")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), token);
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private Account learner() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private JsonNode roadmapTopic(Account learner, long topicId) throws Exception {
        var road = read(getJson("/api/me/courses/" + course + "/roadmap", learner).andExpect(status().isOk()));
        for (var lv : road.get("levels")) {
            for (var t : lv.get("topics")) {
                if (t.get("id").asLong() == topicId) {
                    return t;
                }
            }
        }
        throw new AssertionError("topic not in roadmap");
    }

    private long longOf(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    /** Phần nguồn: 2 bài giảng (một nháp), 2 bộ (một gắn bài trong phần, một gắn bài ngoài phần), nhóm cha/con, đủ bảng con. */
    private record Fx(long section, long l1, long l2, long bank, long bank2, long part, long group, long q1, long qArchived, long q3,
                      long assignmentRule, int version) {}

    private Fx rich() throws Exception {
        long lFirst = lesson(topic, "Đầu", 0, "PUBLISHED");
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long l2 = lesson(topic, "L2", 2, "DRAFT");
        long lOut = lesson(topic, "Ngoài phần", 3, "PUBLISHED");
        long lLast = lesson(topic, "Cuối", 4, "PUBLISHED");
        long bank = bank(topic, "Bộ 1", l1);
        long bank2 = bank(topic, "Bộ 2", lOut);
        save(topic, 0, List.of(sec("Trước", List.of(ref("LESSON", lFirst))),
                        sec("Nguồn", List.of(ref("LESSON", l1), ref("BANK", bank), ref("LESSON", l2), ref("BANK", bank2))),
                        sec("Sau", List.of(ref("LESSON", lLast)))), List.of(ref("LESSON", lOut))).andExpect(status().isOk());
        long section = longOf("select id from topic_sections where topic_id = ? and title = 'Nguồn'", topic);

        jdbc.update("insert into lesson_subtitles (lesson_id, lang, content, cue_count) values (?, 'en', 'WEBVTT', 1), (?, 'vi', 'WEBVTT', 1)", l1, l1);
        jdbc.update("insert into lesson_glossary (lesson_id, phrase, phrase_key, meaning_vi, source) values (?, 'Hello', 'hello', 'Xin chào', 'MANUAL')", l1);

        long part = insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "title", "Part 1", "external_key", "P1"));
        long group = insert("question_groups", Map.of("bank_id", bank, "sort_order", 1, "title", "Nhóm", "part_id", part, "external_key", "G1",
                "audio_asset_id", asset("AUDIO"), "transcript_html", "<p>t</p>", "play_limit", 2));
        jdbc.update("update question_groups set layout = ?::jsonb where id = ?", "{\"kind\":\"TEXT\",\"html\":\"<p>x</p>\"}", group);
        long q1 = choiceQuestion(bank, 1, "Câu 1");
        jdbc.update("update questions set group_id = ?, external_key = 'Q1', topic_tags = '{GRAMMAR}', prompt_html = '<p>Câu 1</p>' where id = ?", group, q1);
        long qArchived = choiceQuestion(bank, 2, "Câu ẩn");
        jdbc.update("update questions set group_id = ?, archived_at = current_timestamp where id = ?", group, qArchived);
        long q3 = choiceQuestion(bank, 3, "Câu lẻ");
        choiceQuestion(bank2, 1, "Câu bộ 2");
        insert("question_hints", Map.of("question_id", q1, "content", "Gợi ý", "sort_order", 0, "detail", "Chi tiết"));
        insert("question_media", Map.of("question_id", q1, "asset_id", asset("IMAGE"), "role", "DIAGRAM", "display_size", "MD", "alt_text", "Ảnh"));
        jdbc.update("insert into question_grammar_tags (question_id, grammar_element_id) select ?, min(id) from grammar_elements", q1);
        insert("bank_faqs", Map.of("bank_id", bank, "sort_order", 0, "question", "Hỏi?", "answer", "Đáp"));
        insert("exam_band_rules", Map.of("bank_id", bank, "skill", "LISTENING", "band", 5.0, "min_percent", 40));
        long rule = insert("forced_listening_rules", Map.of("scope_key", "B:" + bank, "bank_id", bank, "play_limit", 2, "pass_pct_total", 60,
                "hint_every_n", 2, "wrong_threshold", 3));
        insert("forced_listening_group_thresholds", Map.of("rule_id", rule, "group_id", group, "pass_pct", 70));
        long cls = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", java.sql.Date.valueOf("2026-01-01"),
                "ends_on", java.sql.Date.valueOf("2026-12-31"), "mode", "ONLINE", "capacity", 10));
        long asg = insert("assignments", Map.of("class_id", cls, "bank_id", bank, "due_at", OffsetDateTime.parse("2030-01-01T00:00:00Z"),
                "created_by", admin.id()));
        long asgRule = insert("forced_listening_rules", Map.of("scope_key", "A:" + asg, "bank_id", bank, "assignment_id", asg,
                "play_limit", 1, "pass_pct_total", 50, "hint_every_n", 1, "wrong_threshold", 1));
        return new Fx(section, l1, l2, bank, bank2, part, group, q1, qArchived, q3, asgRule, 1);
    }

    private long newSection(JsonNode layout) {
        return layout.at("/sections/2/id").asLong();
    }

    private long copiedBank(long newSection, String title) {
        return longOf("select id from question_banks where section_id = ? and title = ?", newSection, title);
    }

    // ---- 1. chép đủ ----

    @Test
    void copiesEverythingAsDraftRightAfterTheSource() throws Exception {
        var f = rich();
        var res = read(dup(topic, f.section(), f.version()).andExpect(status().isCreated()));

        long copy = newSection(res);
        assertEquals(2, res.get("version").asInt());
        assertEquals(List.of("Trước", "Nguồn", "Nguồn (bản sao)", "Sau"), titles(res));
        assertEquals(f.section(), res.at("/sections/1/id").asLong());
        assertNotEquals(f.section(), copy);
        assertEquals(List.of("LESSON", "BANK", "LESSON", "BANK"), kinds(res.at("/sections/2/items")));
        assertEquals(2, count("select layout_version from topics where id = ?", topic));
        assertEquals(List.of(0, 1, 2, 3), jdbc.queryForList("select sort_order from topic_sections where topic_id = ? order by sort_order", Integer.class, topic));
        // sort_order của mục liên tục 0..n-1 trên cả topic: 1 + 4 + 4 + 1 + 1 bài/bộ
        assertEquals(11, count("select count(*) from (select sort_order from lessons where topic_id = ? union all"
                + " select sort_order from question_banks where topic_id = ?) x", topic, topic));
        assertEquals(11, count("select count(distinct sort_order) from (select sort_order from lessons where topic_id = ? union all"
                + " select sort_order from question_banks where topic_id = ?) x", topic, topic));
        assertEquals(10, count("select max(sort_order) from (select sort_order from lessons where topic_id = ? union all"
                + " select sort_order from question_banks where topic_id = ?) x", topic, topic));

        // bài giảng: mọi trạng thái đều thành DRAFT, kèm phụ đề và từ giải nghĩa; video dùng chung khóa
        assertEquals(2, count("select count(*) from lessons where section_id = ?", copy));
        assertEquals(2, count("select count(*) from lessons where section_id = ? and status = 'DRAFT'", copy));
        assertEquals(2, count("select count(*) from lessons where section_id = ? and video_ref = 'abc' and video_source = 'YOUTUBE'", copy));
        long newL1 = longOf("select id from lessons where section_id = ? and title = 'L1'", copy);
        assertEquals(2, count("select count(*) from lesson_subtitles where lesson_id = ?", newL1));
        assertEquals(1, count("select count(*) from lesson_glossary where lesson_id = ?", newL1));

        // bộ: DRAFT; lesson_id trỏ bài mới khi bài nằm trong phần, null khi bài ở ngoài
        long nb = copiedBank(copy, "Bộ 1");
        long nb2 = copiedBank(copy, "Bộ 2");
        assertEquals(2, count("select count(*) from question_banks where section_id = ? and status = 'DRAFT'", copy));
        assertEquals(newL1, longOf("select lesson_id from question_banks where id = ?", nb));
        assertEquals(0, count("select count(*) from question_banks where id = ? and lesson_id is not null", nb2));
        assertEquals(1, count("select count(*) from question_banks where lesson_id = ?", f.l1())); // chỉ bộ gốc trỏ bài gốc

        // nhóm: part_id ánh xạ sang nhóm cha mới
        long newPart = longOf("select id from question_groups where bank_id = ? and external_key = 'P1'", nb);
        long newGroup = longOf("select id from question_groups where bank_id = ? and external_key = 'G1'", nb);
        assertNotEquals(f.part(), newPart);
        assertEquals(newPart, longOf("select part_id from question_groups where id = ?", newGroup));
        assertEquals(1, count("select count(*) from question_groups g join question_groups o on o.id = ? where g.id = ? and g.layout = o.layout"
                + " and g.audio_asset_id = o.audio_asset_id and g.transcript_html = o.transcript_html and g.play_limit = o.play_limit"
                + " and g.import_batch_id is null", f.group(), newGroup));

        // câu: bỏ câu ẩn; group_id ánh xạ; answer_version 1; khóa ngoài cũ giữ nguyên
        assertEquals(2, count("select count(*) from questions where bank_id = ?", nb));
        long nq1 = longOf("select id from questions where bank_id = ? and external_key = 'Q1'", nb);
        assertEquals(newGroup, longOf("select group_id from questions where id = ?", nq1));
        assertEquals(1, count("select count(*) from questions n join questions o on o.id = ? where n.id = ? and n.prompt = o.prompt"
                + " and n.topic_tags = o.topic_tags and n.prompt_html = o.prompt_html and n.answer_version = 1"
                + " and n.import_batch_id is null and n.archived_at is null", f.q1(), nq1));
        assertEquals(0, count("select count(*) from questions where bank_id = ? and prompt = 'Câu ẩn'", nb));
        assertEquals(2, count("select count(*) from question_choices where question_id = ?", nq1));
        assertEquals(1, count("select count(*) from question_choices where question_id = ? and is_correct and content_html = '<b>Đúng</b>'", nq1));
        assertEquals(1, count("select count(*) from question_hints where question_id = ? and detail = 'Chi tiết'", nq1));
        assertEquals(1, count("select count(*) from question_media n join question_media o on o.question_id = ? where n.question_id = ?"
                + " and n.asset_id = o.asset_id", f.q1(), nq1));
        assertEquals(1, count("select count(*) from question_grammar_tags where question_id = ?", nq1));
        assertEquals(1, count("select count(*) from bank_faqs where bank_id = ?", nb));
        assertEquals(1, count("select count(*) from exam_band_rules where bank_id = ?", nb));

        // luật nghe ép mặc định: scope_key theo ForcedRule.ofBank; luật theo bài giao không chép
        assertEquals(1, count("select count(*) from forced_listening_rules where bank_id = ? and assignment_id is null and scope_key = ?",
                nb, "B:" + nb));
        assertEquals(1, count("select count(*) from forced_listening_group_thresholds t join forced_listening_rules r on r.id = t.rule_id"
                + " where r.bank_id = ? and t.group_id = ? and t.pass_pct = 70", nb, newGroup));
        assertEquals(1, count("select count(*) from forced_listening_rules where assignment_id is not null and bank_id = ?", f.bank()));

        assertEquals(1, count("select count(*) from audit_logs where action = 'DUPLICATE' and target_type = 'TOPIC_SECTION' and target_id = ?"
                + " and after_value ->> 'sourceSectionId' = ?", String.valueOf(copy), String.valueOf(f.section())));
    }

    private static List<String> titles(JsonNode layout) {
        List<String> out = new ArrayList<>();
        layout.get("sections").forEach(s -> out.add(s.get("title").asText()));
        return out;
    }

    private static List<String> kinds(JsonNode items) {
        List<String> out = new ArrayList<>();
        items.forEach(i -> out.add(i.get("kind").asText()));
        return out;
    }

    // ---- 2. độc lập với bản gốc ----

    @Test
    void editingOrDeletingTheCopyLeavesTheOriginalAndTopicCanBeDeleted() throws Exception {
        var f = rich();
        var res = read(dup(topic, f.section(), f.version()).andExpect(status().isCreated()));
        long copy = newSection(res);
        long nb = copiedBank(copy, "Bộ 1");
        long nq1 = longOf("select id from questions where bank_id = ? and external_key = 'Q1'", nb);

        jdbc.update("update questions set prompt = 'Đã sửa' where id = ?", nq1);
        jdbc.update("update question_choices set content = 'Đã sửa' where question_id = ?", nq1);
        send(delete(CMS + "/lessons/" + longOf("select id from lessons where section_id = ? and title = 'L2'", copy)), admin.accessToken())
                .andExpect(status().isNoContent());

        assertEquals("Câu 1", jdbc.queryForObject("select prompt from questions where id = ?", String.class, f.q1()));
        assertEquals(0, count("select count(*) from question_choices where question_id = ? and content = 'Đã sửa'", f.q1()));
        assertEquals(1, count("select count(*) from lessons where id = ?", f.l2()));
        assertEquals(3, count("select count(*) from lessons where section_id = ? or section_id = ?", f.section(), copy));

        // bài giao của bản gốc chặn xóa topic (đúng thiết kế); gỡ nó rồi xóa để chứng minh bản sao không cản
        jdbc.update("delete from forced_listening_rules where assignment_id is not null and bank_id = ?", f.bank());
        jdbc.update("delete from assignments where bank_id = ?", f.bank());
        send(delete(CMS + "/topics/" + topic), admin.accessToken()).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from topics where id = ?", topic));
        assertEquals(0, count("select count(*) from questions where bank_id in (select id from question_banks where topic_id = ?)", topic));
    }

    // ---- 3, 4. học viên, tiến độ, câu ẩn ----

    @Test
    void learnersDoNotSeeTheDraftCopyAndProgressStaysWithTheOriginal() throws Exception {
        var f = rich();
        var learner = learner();
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec) values (?, ?, 30)", learner.id(), f.l1());
        postJson("/api/banks/" + f.bank() + "/attempts", learner, Map.of()).andExpect(status().isCreated());
        var before = roadmapTopic(learner, topic);

        var res = read(dup(topic, f.section(), f.version()).andExpect(status().isCreated()));
        long copy = newSection(res);

        // lộ trình (kể cả khóa/mở theo học tuần tự) giữ nguyên vì bản sao còn nháp
        assertEquals(before, roadmapTopic(learner, topic));
        assertEquals(1, count("select count(*) from lesson_progress where lesson_id = ?", f.l1()));
        assertEquals(0, count("select count(*) from lesson_progress where lesson_id in (select id from lessons where section_id = ?)", copy));
        assertEquals(0, count("select count(*) from student_exercise_attempts where bank_id in (select id from question_banks where section_id = ?)", copy));
        assertEquals(1, count("select count(*) from student_exercise_attempts where bank_id = ?", f.bank()));
    }

    // ---- 5. lỗi ----

    @Test
    void staleVersionForeignSectionStudentAndLimitsAreRejectedWithoutWrites() throws Exception {
        var f = rich();
        long other = newTopic(true);
        long otherSection = insert("topic_sections", Map.of("topic_id", other, "title", "Khác"));
        int[] before = snapshot();

        dup(topic, f.section(), 0).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("layout_changed"));
        dup(topic, f.section(), null).andExpect(status().isBadRequest());
        dup(topic, otherSection, f.version()).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("section_not_found"));
        dup(topic, 987_654_321L, f.version()).andExpect(status().isNotFound());
        dup(987_654_321L, f.section(), f.version()).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("topic_not_found"));
        dup(topic, f.section(), f.version(), student(0).accessToken()).andExpect(status().isForbidden());
        assertEquals(before[0], snapshot()[0]);
        assertEquals(before[1], snapshot()[1]);

        // bấm hai lần cùng version: lần hai 409, chỉ một bản sao
        dup(topic, f.section(), f.version()).andExpect(status().isCreated());
        dup(topic, f.section(), f.version()).andExpect(status().isConflict());
        assertEquals(before[0] + 1, snapshot()[0]);

        // vượt 50 phần
        long full = newTopic(true);
        jdbc.update("insert into topic_sections (topic_id, title, sort_order) select ?, 'P' || g, g from generate_series(0, 49) g", full);
        long fullSection = longOf("select min(id) from topic_sections where topic_id = ?", full);
        dup(full, fullSection, 0).andExpect(status().isBadRequest());
        assertEquals(50, count("select count(*) from topic_sections where topic_id = ?", full));

        // vượt 500 mục
        long crowded = newTopic(true);
        long crowdedSection = insert("topic_sections", Map.of("topic_id", crowded, "title", "Đông"));
        jdbc.update("insert into lessons (topic_id, type, title, status, sort_order) select ?, 'VOCABULARY', 'L' || g, 'DRAFT', g from generate_series(1, 500) g", crowded);
        jdbc.update("update lessons set section_id = ? where id = (select min(id) from lessons where topic_id = ?)", crowdedSection, crowded);
        dup(crowded, crowdedSection, 0).andExpect(status().isBadRequest());
        assertEquals(500, count("select count(*) from lessons where topic_id = ?", crowded));
        assertEquals(0, count("select layout_version from topics where id = ?", crowded));
    }

    /** [số phần, số bộ+bài giảng+câu hỏi+lựa chọn] toàn bảng, để so trước/sau. */
    private int[] snapshot() {
        return new int[] {count("select count(*) from topic_sections"),
                count("select (select count(*) from lessons) + (select count(*) from question_banks) + (select count(*) from questions)"
                        + " + (select count(*) from question_choices) + (select count(*) from question_groups)")};
    }

    @Test
    void failureHalfWayLeavesNothingBehind() throws Exception {
        var f = rich();
        int[] before = snapshot();
        jdbc.execute("create or replace function test_fail_faq() returns trigger as $$ begin raise exception 'boom'; end $$ language plpgsql");
        jdbc.execute("create trigger trg_test_fail_faq before insert on bank_faqs for each row execute function test_fail_faq()");
        try {
            var r = dup(topic, f.section(), f.version());
            assertTrue(r.andReturn().getResponse().getStatus() >= 500);
        } catch (Exception expected) {
            // ngoại lệ lan ra qua MockMvc cũng là thất bại
        } finally {
            jdbc.execute("drop trigger trg_test_fail_faq on bank_faqs");
            jdbc.execute("drop function test_fail_faq()");
        }
        assertEquals(before[0], snapshot()[0]);
        assertEquals(before[1], snapshot()[1]);
        assertEquals(1, count("select layout_version from topics where id = ?", topic));
    }

    // ---- 6. bản sao xuất bản rồi làm bài ----

    @Test
    void publishedCopyCanBeAttemptedAndGraded() throws Exception {
        var f = rich();
        var res = read(dup(topic, f.section(), f.version()).andExpect(status().isCreated()));
        long copy = newSection(res);
        jdbc.update("update lessons set status = 'PUBLISHED' where section_id = ?", copy);
        jdbc.update("update question_banks set status = 'PUBLISHED' where section_id = ?", copy);
        long nb = copiedBank(copy, "Bộ 1");
        long nq = longOf("select id from questions where bank_id = ? and external_key = 'Q1'", nb);
        long right = longOf("select id from question_choices where question_id = ? and is_correct", nq);

        var learner = learner();
        long attempt = idOf(postJson("/api/banks/" + nb + "/attempts", learner, Map.of()).andExpect(status().isCreated()), "id");
        postJson("/api/attempts/" + attempt + "/questions/" + nq + "/check", learner, Map.of("answer", Map.of("choiceId", right)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.correct").value(true));
    }

    // ---- 7. chặn lệch lược đồ ----

    @Test
    void copiedColumnsPlusSkippedColumnsCoverEveryColumnOfTheCopiedTables() {
        for (var t : SectionContentCopier.tables(0)) {
            Set<String> expected = new HashSet<>(jdbc.queryForList(
                    "select column_name from information_schema.columns where table_schema = 'public' and table_name = ?", String.class, t.name()));
            Set<String> covered = new HashSet<>(t.columns().keySet());
            covered.addAll(t.skipped());
            assertEquals(expected, covered, "Bảng " + t.name() + " đổi cột: cập nhật SectionContentCopier (chép hoặc bỏ có chủ ý)");
        }
    }

    // ---- 8. số câu lệnh không tăng theo số câu hỏi ----

    @Test
    void statementCountDoesNotGrowWithQuestionCount() {
        int small = copyStatements(3);
        int large = copyStatements(40);
        assertTrue(small > 0);
        assertEquals(small, large);
    }

    private int copyStatements(int questions) {
        long t = newTopic(true);
        long src = insert("topic_sections", Map.of("topic_id", t, "title", "Nguồn"));
        long dst = insert("topic_sections", Map.of("topic_id", t, "title", "Đích"));
        long b = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "DRAFT", "mode", "PRACTICE", "section_id", src));
        for (int i = 0; i < questions; i++) {
            choiceQuestion(b, i, "Câu " + i);
        }
        var counting = new Counting(dataSource);
        var copied = tx.execute(s -> new SectionContentCopier(counting).copy(t, src, dst));
        assertEquals(questions, copied.questions());
        assertEquals(2 * questions, count("select count(*) from question_choices where question_id in (select id from questions where bank_id in"
                + " (select id from question_banks where section_id = ?))", dst));
        return counting.statements;
    }

    private static final class Counting extends JdbcTemplate {
        int statements;

        Counting(DataSource ds) {
            super(ds);
        }

        @Override
        public int update(String sql) {
            statements++;
            return super.update(sql);
        }

        @Override
        public void execute(String sql) {
            statements++;
            super.execute(sql);
        }
    }
}
