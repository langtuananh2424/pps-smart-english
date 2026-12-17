package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.catalog.repository.TopicRepository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** FR-LMS-06 (D-226): phần học linh hoạt trong topic: lưu bố cục, đọc ở CMS, lộ trình, danh mục, xóa. */
class TopicLayoutTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired TopicRepository topicRepo;
    @Autowired TransactionTemplate tx;

    private Account admin;
    private long course;
    private String slug;
    private long level;
    private long topic;

    @BeforeEach
    void setUp() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
        slug = "layout-" + UUID.randomUUID();
        course = insert("courses", Map.of("slug", slug, "title", "Khóa", "status", "PUBLISHED", "target_type", "IELTS"));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = newTopic();
    }

    // ---- dữ liệu mẫu ----

    private long newTopic() {
        return insert("topics", Map.of("level_id", level, "title", "Unit", "is_free_trial", false, "status", "PUBLISHED",
                "sort_order", (int) (System.nanoTime() % 1000)));
    }

    private long lesson(long topicId, String title, int order, String status) {
        return insert("lessons", Map.of("topic_id", topicId, "type", "VOCABULARY", "title", title, "status", status,
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60, "sort_order", order));
    }

    private long bank(long topicId, String title, String mode, String status) {
        var cols = new HashMap<String, Object>(Map.of("topic_id", topicId, "title", title, "is_trial", false,
                "status", status, "mode", mode));
        return insert("question_banks", cols);
    }

    private static Map<String, Object> ref(String kind, long id) {
        return Map.of("kind", kind, "id", id);
    }

    private static Map<String, Object> sec(Long id, String title, String skill, List<Map<String, Object>> items) {
        var m = new HashMap<String, Object>();
        m.put("id", id);
        m.put("title", title);
        m.put("skill", skill);
        m.put("items", items);
        return m;
    }

    private static Map<String, Object> body(int version, List<Map<String, Object>> sections, List<Map<String, Object>> unsectioned) {
        return Map.of("version", version, "sections", sections, "unsectioned", unsectioned);
    }

    private ResultActions save(long topicId, Object body) throws Exception {
        return send(MockMvcRequestBuilders.put(CMS + "/topics/" + topicId + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), admin.accessToken());
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    /** "KIND:id" theo thứ tự, để so sánh gọn. */
    private static List<String> keys(JsonNode items) {
        List<String> out = new ArrayList<>();
        items.forEach(i -> out.add(i.get("kind").asText() + ":" + i.get("id").asLong()));
        return out;
    }

    private static List<String> keys(String... k) {
        return List.of(k);
    }

    private JsonNode cmsTopic(long topicId) throws Exception {
        var tree = read(send(get(CMS + "/courses/" + course), admin.accessToken()).andExpect(status().isOk()));
        for (var lv : tree.get("levels")) {
            for (var t : lv.get("topics")) {
                if (t.get("topic").get("id").asLong() == topicId) {
                    return t;
                }
            }
        }
        throw new AssertionError("topic not in tree");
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

    private Account learner() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private int layoutVersion(long topicId) {
        return count("select layout_version from topics where id = ?", topicId);
    }

    // ---- 1. lưu bố cục xen kẽ, đọc lại ở CMS và lộ trình ----

    @Test
    void interleavedLayoutIsSavedAndReadBackInOrderByCmsAndRoadmap() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long l2 = lesson(topic, "L2", 2, "PUBLISHED");
        long l3 = lesson(topic, "L3", 3, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        long b2 = bank(topic, "B2", "PRACTICE", "PUBLISHED");
        long exam = bank(topic, "Thi", "EXAM", "PUBLISHED");

        var res = read(save(topic, body(0,
                List.of(sec(null, "  Từ vựng ", "VOCABULARY", List.of(ref("LESSON", l2), ref("BANK", b1))),
                        sec(null, "Luyện", null, List.of(ref("BANK", b2), ref("LESSON", l1)))),
                List.of(ref("LESSON", l3)))).andExpect(status().isOk()));

        assertEquals(1, res.get("version").asInt());
        assertEquals("Từ vựng", res.at("/sections/0/title").asText());
        assertEquals("VOCABULARY", res.at("/sections/0/skill").asText());
        assertTrue(res.at("/sections/1/skill").isNull());
        long secA = res.at("/sections/0/id").asLong();
        assertEquals(keys("LESSON:" + l2, "BANK:" + b1), keys(res.at("/sections/0/items")));

        assertEquals(0, count("select sort_order from lessons where id = ?", l2));
        assertEquals(1, count("select sort_order from question_banks where id = ?", b1));
        assertEquals(2, count("select sort_order from question_banks where id = ?", b2));
        assertEquals(3, count("select sort_order from lessons where id = ?", l1));
        assertEquals(4, count("select sort_order from lessons where id = ?", l3));
        assertEquals(secA, jdbc.queryForObject("select section_id from lessons where id = ?", Long.class, l2));
        assertEquals(null, jdbc.queryForObject("select section_id from lessons where id = ?", Long.class, l3));
        assertEquals(1, count("select count(*) from audit_logs where action = 'UPDATE' and target_type = 'TOPIC_LAYOUT' and target_id = ?",
                String.valueOf(topic)));

        // cây CMS: layout + banks (bộ EXAM không phải mục)
        var node = cmsTopic(topic);
        assertEquals(1, node.at("/layout/version").asInt());
        assertEquals(keys("BANK:" + b2, "LESSON:" + l1), keys(node.at("/layout/sections/1/items")));
        assertEquals(keys("LESSON:" + l3), keys(node.at("/layout/unsectioned")));
        assertEquals(List.of(b1, b2), List.of(node.at("/banks/0/id").asLong(), node.at("/banks/1/id").asLong()));
        assertEquals(2, node.get("banks").size());
        assertEquals(3, node.get("lessons").size());

        // lộ trình học viên: bài giảng theo sort_order chung, phần + nhóm cuối chưa xếp
        var road = roadmapTopic(learner(), topic);
        assertEquals(List.of(l2, l1, l3), List.of(road.at("/lessons/0/id").asLong(), road.at("/lessons/1/id").asLong(),
                road.at("/lessons/2/id").asLong()));
        assertEquals(List.of(b1, b2), List.of(road.at("/banks/0/id").asLong(), road.at("/banks/1/id").asLong()));
        assertEquals(3, road.get("sections").size());
        assertEquals(keys("LESSON:" + l2, "BANK:" + b1), keys(road.at("/sections/0/items")));
        assertEquals(keys("BANK:" + b2, "LESSON:" + l1), keys(road.at("/sections/1/items")));
        assertTrue(road.at("/sections/2/id").isNull());
        assertTrue(road.at("/sections/2/title").isNull());
        assertEquals(keys("LESSON:" + l3), keys(road.at("/sections/2/items")));

        // lưu lần nữa với version mới: bỏ một phần, mục chuyển sang chưa xếp phần; version tăng thêm 1
        var again = read(save(topic, body(1, List.of(sec(secA, "Đổi tên", "GRAMMAR", List.of(ref("LESSON", l2), ref("BANK", b1), ref("BANK", b2)))),
                List.of(ref("LESSON", l1), ref("LESSON", l3)))).andExpect(status().isOk()));
        assertEquals(2, again.get("version").asInt());
        assertEquals(secA, again.at("/sections/0/id").asLong());
        assertEquals(1, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(2, layoutVersion(topic));
        assertEquals(keys("LESSON:" + l1, "LESSON:" + l3), keys(cmsTopic(topic).at("/layout/unsectioned")));
    }

    @Test
    void emptySectionsFallBackToTheOldDisplay() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        save(topic, body(0, List.of(sec(null, "Phần", null, List.of(ref("BANK", b1)))), List.of(ref("LESSON", l1))))
                .andExpect(status().isOk());
        save(topic, body(1, List.of(), List.of(ref("BANK", b1), ref("LESSON", l1)))).andExpect(status().isOk());

        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
        var road = roadmapTopic(learner(), topic);
        assertEquals(0, road.get("sections").size());
        assertEquals(keys("LESSON:" + l1, "BANK:" + b1), keys(cmsTopic(topic).at("/layout/unsectioned")));
    }

    @Test
    void sectionHoldingABankTurnedIntoAnExamCanStillBeDeleted() throws Exception {
        long b1 = bank(topic, "B1", "PRACTICE", "DRAFT");
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("BANK", b1)))), List.of())).andExpect(status().isOk());
        jdbc.update("update question_banks set mode = 'EXAM' where id = ?", b1);

        save(topic, body(1, List.of(), List.of())).andExpect(status().isOk());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(1, count("select count(*) from question_banks where id = ? and section_id is null", b1));
    }

    // ---- 2, 3. xung đột và kiểm tra dữ liệu ----

    @Test
    void staleVersionIs409AndChangesNothing() throws Exception {
        long l1 = lesson(topic, "L1", 5, "PUBLISHED");
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1)))), List.of())).andExpect(status().isOk());

        save(topic, body(0, List.of(), List.of(ref("LESSON", l1)))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("layout_changed"));
        assertEquals(1, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(1, layoutVersion(topic));
    }

    @Test
    void missingExtraOrForeignItemsAre409WithoutWrites() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        long exam = bank(topic, "Thi", "EXAM", "PUBLISHED");
        long other = newTopic();
        long foreign = lesson(other, "Khác", 7, "PUBLISHED");
        long foreignBank = bank(other, "Bộ khác", "PRACTICE", "PUBLISHED");

        var missing = body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1)))), List.of());
        var extraForeign = body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1), ref("LESSON", foreign)))),
                List.of(ref("BANK", b1)));
        var swapped = body(0, List.of(), List.of(ref("LESSON", l1), ref("BANK", foreignBank)));
        var withExam = body(0, List.of(), List.of(ref("LESSON", l1), ref("BANK", b1), ref("BANK", exam)));
        var nonexistent = body(0, List.of(), List.of(ref("LESSON", l1), ref("BANK", b1), ref("LESSON", 999_999_999L)));
        for (var bad : List.of(missing, extraForeign, swapped, withExam, nonexistent)) {
            save(topic, bad).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("layout_changed"));
        }
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(0, layoutVersion(topic));
        assertEquals(7, count("select sort_order from lessons where id = ?", foreign));
        assertEquals(0, count("select count(*) from lessons where section_id is not null and topic_id in (?, ?)", topic, other));
    }

    @Test
    void malformedBodiesAre400() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        var all = List.of(ref("LESSON", l1), ref("BANK", b1));
        long otherSection = insert("topic_sections", Map.of("topic_id", newTopic(), "title", "Của topic khác"));

        // trùng mục, tên trống, tên quá dài, id phần của topic khác, id phần lặp, loại mục lạ
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1), ref("LESSON", l1)))), List.of(ref("BANK", b1))))
                .andExpect(status().isBadRequest());
        save(topic, body(0, List.of(sec(null, "   ", null, all)), List.of())).andExpect(status().isBadRequest());
        save(topic, body(0, List.of(sec(null, "x".repeat(201), null, all)), List.of())).andExpect(status().isBadRequest());
        save(topic, body(0, List.of(sec(null, "a\0b", null, all)), List.of())).andExpect(status().isBadRequest());
        save(topic, body(0, List.of(sec(otherSection, "A", null, all)), List.of())).andExpect(status().isBadRequest());
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1))), sec(null, "B", null, List.of(ref("BANK", b1)))), List.of()))
                .andExpect(status().isOk());
        long first = jdbc.queryForObject("select min(id) from topic_sections where topic_id = ?", Long.class, topic);
        save(topic, body(1, List.of(sec(first, "A", null, List.of(ref("LESSON", l1))), sec(first, "B", null, List.of(ref("BANK", b1)))),
                List.of())).andExpect(status().isBadRequest());
        save(topic, body(1, List.of(sec(null, "A", null, List.of(Map.of("kind", "CARD", "id", l1)))), List.of(ref("BANK", b1))))
                .andExpect(status().isBadRequest());
        save(topic, Map.of("version", 1, "unsectioned", List.of())).andExpect(status().isBadRequest());
        save(topic, Map.of("sections", List.of())).andExpect(status().isBadRequest());
        assertEquals(1, layoutVersion(topic));
    }

    @Test
    void sectionAndItemCountsAreCapped() throws Exception {
        var many = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < 51; i++) {
            many.add(sec(null, "P" + i, null, List.of()));
        }
        save(topic, body(0, many, List.of())).andExpect(status().isBadRequest());

        var items = new ArrayList<Map<String, Object>>();
        for (long i = 1; i <= 501; i++) {
            items.add(ref("LESSON", i));
        }
        save(topic, body(0, List.of(), items)).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
    }

    @Test
    void unknownTopicIs404AndStudentsAreForbidden() throws Exception {
        save(987_654_321L, body(0, List.of(), List.of())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("topic_not_found"));
        var s = student(0);
        send(MockMvcRequestBuilders.put(CMS + "/topics/" + topic + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body(0, List.of(), List.of()))), s.accessToken())
                .andExpect(status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.put(CMS + "/topics/" + topic + "/layout").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // ---- 4, 5. học viên và khách ----

    @Test
    void topicWithoutSectionsKeepsTheOldRoadmapShapeAndOrder() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        long b2 = bank(topic, "B2", "PRACTICE", "PUBLISHED");
        jdbc.update("update question_banks set sort_order = 9 where id = ?", b1); // sort_order bộ không ảnh hưởng khi chưa chia phần

        var road = roadmapTopic(learner(), topic);
        assertEquals(0, road.get("sections").size());
        assertEquals(List.of(b1, b2), List.of(road.at("/banks/0/id").asLong(), road.at("/banks/1/id").asLong()));
        assertEquals(l1, road.at("/lessons/0/id").asLong());
        var detail = read(mvc.perform(get("/api/catalog/courses/" + slug)).andExpect(status().isOk()));
        assertEquals(0, detail.at("/levels/0/topics/0/sections").size());
    }

    @Test
    void draftOnlySectionsAreHiddenAndLooseItemsFormTheLastGroup() throws Exception {
        long lDraft = lesson(topic, "Nháp", 1, "DRAFT");
        long bDraft = bank(topic, "Bộ nháp", "PRACTICE", "DRAFT");
        long lPub = lesson(topic, "Đã xuất bản", 2, "PUBLISHED");
        long bPub = bank(topic, "Bộ xuất bản", "PRACTICE", "PUBLISHED");
        long lHidden = lesson(topic, "Bài nháp có bộ", 3, "DRAFT");
        long bOnDraftLesson = insert("question_banks", Map.of("topic_id", topic, "title", "Bộ gắn bài nháp", "is_trial", false,
                "status", "PUBLISHED", "mode", "PRACTICE", "lesson_id", lHidden));

        // phần 1 chỉ có mục nháp (kể cả bộ gắn bài nháp), phần 2 có bài đã xuất bản, bộ xuất bản chưa xếp
        save(topic, body(0, List.of(
                sec(null, "Chỉ nháp", null, List.of(ref("LESSON", lDraft), ref("BANK", bDraft), ref("BANK", bOnDraftLesson))),
                sec(null, "Có bài", null, List.of(ref("LESSON", lPub), ref("LESSON", lHidden)))), List.of(ref("BANK", bPub))))
                .andExpect(status().isOk());

        var learner = learner();
        var road = roadmapTopic(learner, topic);
        assertEquals(2, road.get("sections").size());
        assertEquals("Có bài", road.at("/sections/0/title").asText());
        assertEquals(keys("LESSON:" + lPub), keys(road.at("/sections/0/items")));
        assertTrue(road.at("/sections/1/id").isNull());
        assertEquals(keys("BANK:" + bPub), keys(road.at("/sections/1/items")));

        // không phần nào hiển thị: không trả phần, kể cả nhóm cuối
        jdbc.update("update lessons set status = 'DRAFT' where id = ?", lPub);
        assertEquals(0, roadmapTopic(learner, topic).get("sections").size());

        // khách: chỉ mục LESSON đã xuất bản
        jdbc.update("update lessons set status = 'PUBLISHED' where id = ?", lPub);
        var detail = read(mvc.perform(get("/api/catalog/courses/" + slug)).andExpect(status().isOk()));
        var guest = detail.at("/levels/0/topics").get(detail.at("/levels/0/topics").size() - 1);
        for (var t : detail.at("/levels/0/topics")) {
            if (t.get("id").asLong() == topic) {
                guest = t;
            }
        }
        assertEquals(1, guest.get("sections").size());
        assertEquals(keys("LESSON:" + lPub), keys(guest.at("/sections/0/items")));
    }

    // ---- 6. mục mới sau khi đã chia phần ----

    @Test
    void itemsCreatedAfterSectioningLandLastAndUnsectioned() throws Exception {
        long l1 = lesson(topic, "L1", 4, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("BANK", b1), ref("LESSON", l1)))), List.of()))
                .andExpect(status().isOk());

        long newLesson = read(send(MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/lessons").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("type", "VOCABULARY", "title", "Mới", "durationSec", 60, "videoRef", "dQw4w9WgXcQ"))),
                admin.accessToken()).andExpect(status().isCreated())).get("id").asLong();
        long newBank = read(send(MockMvcRequestBuilders.post(CMS + "/topics/" + topic + "/banks").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", "Bộ mới"))), admin.accessToken())
                .andExpect(status().isCreated())).get("id").asLong();

        assertEquals(2, count("select sort_order from lessons where id = ?", newLesson));
        assertEquals(3, count("select sort_order from question_banks where id = ?", newBank));
        var node = cmsTopic(topic);
        assertEquals(keys("LESSON:" + newLesson, "BANK:" + newBank), keys(node.at("/layout/unsectioned")));
        assertEquals(keys("BANK:" + b1, "LESSON:" + l1), keys(node.at("/layout/sections/0/items")));

        // topic chưa chia phần: giữ hành vi cũ (sort_order 0)
        long plain = newTopic();
        lesson(plain, "Cũ", 5, "PUBLISHED");
        long plainLesson = read(send(MockMvcRequestBuilders.post(CMS + "/topics/" + plain + "/lessons").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("type", "VOCABULARY", "title", "Mới", "durationSec", 60, "videoRef", "dQw4w9WgXcQ"))),
                admin.accessToken()).andExpect(status().isCreated())).get("id").asLong();
        assertEquals(0, count("select sort_order from lessons where id = ?", plainLesson));
    }

    // ---- 7. xóa ----

    @Test
    void deletingATopicWithSectionsAndACourseWorks() throws Exception {
        long l1 = lesson(topic, "L1", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PRACTICE", "PUBLISHED");
        save(topic, body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l1))), sec(null, "B", null, List.of(ref("BANK", b1)))),
                List.of())).andExpect(status().isOk());
        assertEquals(2, count("select count(*) from topic_sections where topic_id = ?", topic));

        send(delete(CMS + "/topics/" + topic), admin.accessToken()).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(0, count("select count(*) from topics where id = ?", topic));

        long t2 = newTopic();
        long l2 = lesson(t2, "L2", 1, "PUBLISHED");
        save(t2, body(0, List.of(sec(null, "A", null, List.of(ref("LESSON", l2)))), List.of())).andExpect(status().isOk());
        send(delete(CMS + "/courses/" + course), admin.accessToken()).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", t2));
    }

    // ---- khóa dòng ----

    @Test
    void layoutVersionReadHoldsTheTopicRowLockUntilCommit() throws Exception {
        tx.executeWithoutResult(s -> {
            assertEquals(0, topicRepo.lockLayoutVersion(topic).orElseThrow());
            // kết nối khác không chiếm được dòng topic khi chưa commit
            var other = CompletableFuture.runAsync(() -> new org.springframework.jdbc.core.JdbcTemplate(jdbc.getDataSource())
                    .queryForList("select id from topics where id = ? for update nowait", topic));
            var e = assertThrows(java.util.concurrent.CompletionException.class, other::join);
            assertTrue(e.getCause() instanceof UncategorizedSQLException || e.getCause() instanceof org.springframework.dao.DataAccessException,
                    String.valueOf(e.getCause()));
        });
    }
}
