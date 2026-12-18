package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import jakarta.persistence.EntityManagerFactory;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester (FR-LMS-06, D-226, #183): đồng thời, phân quyền, lộ nội dung nháp/khóa, học tuần tự và tải lớn của phần học. */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class TopicLayoutTesterTest extends AiTestSupport {

    @Autowired EntityManagerFactory emf;
    @Autowired TransactionTemplate tx;
    @Autowired LessonRepository lessonRepo;

    private Account editor;
    private long course;
    private String slug;
    private long level;
    private long topic;

    @BeforeEach
    void setUp() throws Exception {
        editor = withRole("EDITOR");
        slug = "layout-t-" + UUID.randomUUID();
        course = insert("courses", Map.of("slug", slug, "title", "Khóa", "status", "PUBLISHED", "target_type", "IELTS", "sequential", true));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = topic(0);
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ? on conflict do nothing", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private long topic(int order) {
        return insert("topics", Map.of("level_id", level, "title", "Unit " + order, "is_free_trial", false, "status", "PUBLISHED", "sort_order", order));
    }

    private long lesson(long topicId, String title, int order, String status) {
        return insert("lessons", Map.of("topic_id", topicId, "type", "VOCABULARY", "title", title, "status", status,
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60, "sort_order", order));
    }

    private long bank(long topicId, String title, String status) {
        long b = insert("question_banks", Map.of("topic_id", topicId, "title", title, "is_trial", false, "status", status, "mode", "PRACTICE"));
        insert("questions", Map.of("bank_id", b, "type", "CHOICE_ONE", "prompt", "Câu hỏi"));
        return b;
    }

    private static Map<String, Object> ref(String kind, long id) {
        return Map.of("kind", kind, "id", id);
    }

    private static Map<String, Object> sec(String title, List<Map<String, Object>> items) {
        return Map.of("title", title, "items", items);
    }

    private static Map<String, Object> body(int version, List<Map<String, Object>> sections, List<Map<String, Object>> unsectioned) {
        return Map.of("version", version, "sections", sections, "unsectioned", unsectioned);
    }

    private ResultActions save(Account who, long topicId, Object body) throws Exception {
        return send(put("/api/admin/cms/topics/" + topicId + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), who.accessToken());
    }

    private static String text(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Thân lỗi bỏ requestId (khác nhau mỗi yêu cầu). */
    private JsonNode error(ResultActions r) throws Exception {
        var e = (ObjectNode) json.readTree(text(r)).get("error");
        e.remove("requestId");
        return e;
    }

    private JsonNode roadmap(Account learner) throws Exception {
        return json.readTree(text(getJson("/api/me/courses/" + course + "/roadmap", learner).andExpect(status().isOk())));
    }

    private static JsonNode topicIn(JsonNode tree, long id) {
        for (var lv : tree.get("levels")) {
            for (var t : lv.get("topics")) {
                if (t.get("id").asLong() == id) {
                    return t;
                }
            }
        }
        throw new AssertionError("topic " + id + " not in tree");
    }

    private void enroll(Account u) {
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                u.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
    }

    // ---- 2. đồng thời ----

    @Test
    void twoParallelSavesWithTheSameVersionGiveOne200AndOne409() throws Exception {
        long l1 = lesson(topic, "L1", 0, "PUBLISHED");
        long l2 = lesson(topic, "L2", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PUBLISHED");
        var orders = List.of(List.of(ref("LESSON", l1), ref("BANK", b1), ref("LESSON", l2)),
                List.of(ref("BANK", b1), ref("LESSON", l2), ref("LESSON", l1)));
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                int version = round;
                var barrier = new CyclicBarrier(2);
                var calls = new ArrayList<CompletableFuture<Integer>>();
                for (int k = 0; k < 2; k++) {
                    int who = k;
                    calls.add(CompletableFuture.supplyAsync(() -> {
                        try {
                            barrier.await(10, TimeUnit.SECONDS);
                            return save(editor, topic, body(version, List.of(sec("Người " + who, orders.get(who))), List.of()))
                                    .andReturn().getResponse().getStatus();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    }, pool));
                }
                var codes = List.of(calls.get(0).get(30, TimeUnit.SECONDS), calls.get(1).get(30, TimeUnit.SECONDS));
                assertEquals(List.of(200, 409), codes.stream().sorted().toList(), "vòng " + round);

                // dữ liệu đúng là của người thắng, không trộn
                int winner = codes.indexOf(200);
                assertEquals(round + 1, count("select layout_version from topics where id = ?", topic));
                assertEquals(List.of("Người " + winner), jdbc.queryForList("select title from topic_sections where topic_id = ?", String.class, topic));
                long section = jdbc.queryForObject("select id from topic_sections where topic_id = ?", Long.class, topic);
                for (int i = 0; i < 3; i++) {
                    var item = orders.get(winner).get(i);
                    String table = "LESSON".equals(item.get("kind")) ? "lessons" : "question_banks";
                    assertEquals(1, count("select count(*) from " + table + " where id = ? and sort_order = ? and section_id = ?", item.get("id"), i, section));
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(10, count("select count(*) from audit_logs where target_type = 'TOPIC_LAYOUT' and target_id = ?", String.valueOf(topic)));
    }

    /** Lưu tên bài đọc bài trước, ghi sau khi bố cục vừa đổi: không được đưa sort_order về số cũ. */
    @Test
    void renamingALessonWhileTheLayoutIsSavedKeepsTheNewOrder() throws Exception {
        long l1 = lesson(topic, "L1", 0, "PUBLISHED");
        long l2 = lesson(topic, "L2", 1, "PUBLISHED");
        tx.executeWithoutResult(s -> {
            var stale = lessonRepo.findById(l1).orElseThrow(); // như CmsLessonService.patch đã đọc
            int code = CompletableFuture.supplyAsync(() -> {
                try {
                    return save(editor, topic, body(0, List.of(sec("A", List.of(ref("LESSON", l2), ref("LESSON", l1)))), List.of()))
                            .andReturn().getResponse().getStatus();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }).join();
            assertEquals(200, code);
            stale.setTitle("Tên mới");
        });
        assertEquals(0, count("select sort_order from lessons where id = ?", l2));
        assertEquals(1, count("select sort_order from lessons where id = ?", l1));
    }

    // ---- 3. phân quyền và lộ nội dung ----

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "TEACHER", "ASSISTANT", "TRAINING_MANAGER", "SUPPORT", "ACCOUNTANT", "DIRECTOR"})
    void rolesWithoutCmsContentCannotSaveLayouts(String role) throws Exception {
        save(withRole(role), topic, body(0, List.of(sec("A", List.of())), List.of())).andExpect(status().isForbidden());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", topic));
        assertEquals(0, count("select layout_version from topics where id = ?", topic));
    }

    /** Không phân biệt được mục/phần "của topic khác" với "không tồn tại", nên không dò được dữ liệu topic khác. */
    @Test
    void foreignIdsAreIndistinguishableFromUnknownIds() throws Exception {
        long other = topic(1);
        long foreign = lesson(other, "Bài bí mật", 3, "DRAFT");
        long foreignSection = insert("topic_sections", Map.of("topic_id", other, "title", "Phần bí mật"));
        var a = save(editor, topic, body(0, List.of(), List.of(ref("LESSON", foreign)))).andExpect(status().isConflict());
        var b = save(editor, topic, body(0, List.of(), List.of(ref("LESSON", 999_999_999L)))).andExpect(status().isConflict());
        assertEquals(error(b), error(a));
        var c = save(editor, topic, body(0, List.of(Map.of("id", foreignSection, "title", "Chiếm")), List.of())).andExpect(status().isBadRequest());
        var d = save(editor, topic, body(0, List.of(Map.of("id", 999_999_999L, "title", "Chiếm")), List.of())).andExpect(status().isBadRequest());
        assertEquals(error(d), error(c));
        assertEquals("Phần bí mật", jdbc.queryForObject("select title from topic_sections where id = ?", String.class, foreignSection));
        assertEquals(1, count("select count(*) from lessons where id = ? and sort_order = 3 and section_id is null", foreign));
    }

    @Test
    void learnersAndGuestsNeverSeeDraftItemsDraftOnlySectionsOrBanksMeantForMembers() throws Exception {
        long pub = lesson(topic, "Bài công khai", 0, "PUBLISHED");
        long draft = lesson(topic, "Bài nháp", 1, "DRAFT");
        long bankPub = bank(topic, "Bộ công khai", "PUBLISHED");
        long bankDraft = bank(topic, "Bộ nháp", "DRAFT");
        save(editor, topic, body(0, List.of(
                sec("Phần có bài", List.of(ref("LESSON", draft), ref("LESSON", pub), ref("BANK", bankDraft))),
                sec("Phần toàn nháp", List.of()),
                sec("Phần chỉ bài tập", List.of(ref("BANK", bankPub)))), List.of())).andExpect(status().isOk());

        String guest = text(mvc.perform(get("/api/catalog/courses/" + slug)).andExpect(status().isOk()));
        var gt = topicIn(json.readTree(guest), topic);
        assertEquals("[{\"kind\":\"LESSON\",\"id\":" + pub + "}]", gt.at("/sections/0/items").toString());
        assertEquals(1, gt.get("sections").size());
        for (String hidden : List.of("Bài nháp", "Bộ nháp", "Phần toàn nháp", "Phần chỉ bài tập", "Bộ công khai", "BANK")) {
            assertFalse(guest.contains(hidden), hidden);
        }

        // chưa mua khóa: unit bị khóa, phần học chỉ trỏ tới mục mà lộ trình vốn đã liệt kê
        var outsider = student(0);
        var road = roadmap(outsider);
        var rt = topicIn(road, topic);
        assertTrue(rt.get("locked").asBoolean());
        assertEquals("PAYWALL", rt.get("lockReason").asText());
        for (String hidden : List.of("Bài nháp", "Bộ nháp", "Phần toàn nháp")) {
            assertFalse(road.toString().contains(hidden), hidden);
        }
        var listed = new ArrayList<String>();
        rt.get("lessons").forEach(l -> listed.add("LESSON:" + l.get("id")));
        rt.get("banks").forEach(b -> listed.add("BANK:" + b.get("id")));
        var referenced = new ArrayList<String>();
        rt.get("sections").forEach(s -> s.get("items").forEach(i -> referenced.add(i.get("kind").asText() + ":" + i.get("id"))));
        assertEquals(listed.stream().sorted().toList(), referenced.stream().sorted().toList());
    }

    /** Tên phần là chữ tự do: HTML và SQL giữ nguyên dạng chữ (web hiển thị bằng React nên không thành thẻ). */
    @Test
    void oddTitlesAreStoredAsPlainText() throws Exception {
        String html = "<img src=x onerror=alert(1)> 'x'; drop table topics; -- 🎧";
        save(editor, topic, body(0, List.of(sec(html, List.of())), List.of())).andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].title").value(html));
    }

    // ---- 4. học tuần tự, tiến độ, XP, học tiếp ----

    private static JsonNode withoutSections(JsonNode road) {
        var copy = road.deepCopy();
        copy.get("levels").forEach(lv -> lv.get("topics").forEach(t -> ((ObjectNode) t).remove("sections")));
        return copy;
    }

    @Test
    void sectioningDoesNotChangeLocksProgressXpOrResume() throws Exception {
        long l1 = lesson(topic, "L1", 0, "PUBLISHED");
        long l2 = lesson(topic, "L2", 1, "PUBLISHED");
        long b1 = bank(topic, "B1", "PUBLISHED");
        long next = topic(1);
        lesson(next, "N1", 0, "PUBLISHED");
        var u = student(0);
        enroll(u);
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, max_position_sec, completed_at) values (?, ?, 60, 60, CURRENT_TIMESTAMP)", u.id(), l1);
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, max_position_sec) values (?, ?, 30, 30)", u.id(), l2);

        String gate = "/api/me/courses/" + course + "/units/" + next + "/gate";
        String today = "/api/me/today?courseId=" + course;
        var roadBefore = roadmap(u);
        String gateBefore = text(getJson(gate, u).andExpect(status().isOk()));
        String todayBefore = text(getJson(today, u).andExpect(status().isOk()));
        assertEquals("SEQUENTIAL", topicIn(roadBefore, next).get("lockReason").asText());

        save(editor, topic, body(0, List.of(sec("Từ vựng", List.of(ref("LESSON", l1), ref("BANK", b1))), sec("Nghe", List.of(ref("LESSON", l2)))), List.of()))
                .andExpect(status().isOk());

        assertEquals(withoutSections(roadBefore), withoutSections(roadmap(u)));
        assertEquals(gateBefore, text(getJson(gate, u).andExpect(status().isOk())));
        assertEquals(todayBefore, text(getJson(today, u).andExpect(status().isOk())));

        // xong bài giảng nhưng còn bộ bài tập trong phần: vẫn khóa; nộp bộ rồi mới mở unit sau
        jdbc.update("update lesson_progress set completed_at = CURRENT_TIMESTAMP where user_id = ? and lesson_id = ?", u.id(), l2);
        assertTrue(topicIn(roadmap(u), next).get("locked").asBoolean());
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id, submitted_at, score, max_score) values (?, ?, CURRENT_TIMESTAMP, 0, 1)", u.id(), b1);
        assertFalse(topicIn(roadmap(u), next).get("locked").asBoolean());
        getJson(gate, u).andExpect(status().isOk()).andExpect(jsonPath("$.locked").value(false));
    }

    /** "Học tiếp" và cổng unit theo thứ tự mới của người soạn khi bố cục đảo bài. */
    @Test
    void gateUsesTheNewOrderForTheFirstUnfinishedLesson() throws Exception {
        long l1 = lesson(topic, "L1", 0, "PUBLISHED");
        long l2 = lesson(topic, "L2", 1, "PUBLISHED");
        long next = topic(1);
        lesson(next, "N1", 0, "PUBLISHED");
        var u = student(0);
        enroll(u);
        jdbc.update("insert into lesson_progress (user_id, lesson_id, watched_sec, max_position_sec) values (?, ?, 30, 30)", u.id(), l2);
        save(editor, topic, body(0, List.of(sec("A", List.of(ref("LESSON", l2)))), List.of(ref("LESSON", l1)))).andExpect(status().isOk());
        getJson("/api/me/courses/" + course + "/units/" + next + "/gate", u).andExpect(status().isOk())
                .andExpect(jsonPath("$.lectures.currentPercent").value(50));
    }

    // ---- 5. tải lớn ----

    private long statements(String url, Account who) throws Exception {
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        var r = who == null ? mvc.perform(get(url)) : getJson(url, who);
        r.andExpect(status().isOk());
        return stats.getPrepareStatementCount();
    }

    @Test
    void fiftySectionsAndFiveHundredItemsSaveAndReadWithConstantQueries() throws Exception {
        var items = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < 250; i++) {
            items.add(ref("LESSON", lesson(topic, "L" + i, i, "PUBLISHED")));
            items.add(ref("BANK", bank(topic, "B" + i, "PUBLISHED")));
        }
        var learner = student(0);
        enroll(learner);
        var urls = new HashMap<String, Account>();
        urls.put("/api/admin/cms/courses/" + course, editor);
        urls.put("/api/me/courses/" + course + "/roadmap", learner);
        urls.put("/api/catalog/courses/" + slug, null);

        save(editor, topic, body(0, List.of(sec("Một phần", items)), List.of())).andExpect(status().isOk());
        var one = new HashMap<String, Long>();
        for (var e : urls.entrySet()) {
            statements(e.getKey(), e.getValue()); // làm nóng cache quyền
            one.put(e.getKey(), statements(e.getKey(), e.getValue()));
        }

        var fifty = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < 50; i++) {
            fifty.add(sec("Phần " + i, items.subList(i * 10, i * 10 + 10)));
        }
        long start = System.nanoTime();
        save(editor, topic, body(1, fifty, List.of())).andExpect(status().isOk());
        System.out.printf("PUT 50 phần/500 mục: %d ms%n", (System.nanoTime() - start) / 1_000_000);

        for (var e : urls.entrySet()) {
            long many = statements(e.getKey(), e.getValue());
            System.out.printf("%s: %d truy vấn với 1 phần, %d với 50 phần%n", e.getKey(), one.get(e.getKey()), many);
            assertEquals(one.get(e.getKey()), many, e.getKey());
        }
        var t = topicIn(roadmap(learner), topic);
        assertEquals(50, t.get("sections").size());
        var flat = new ArrayList<Long>();
        t.get("sections").forEach(s -> s.get("items").forEach(i -> flat.add(i.get("id").asLong())));
        assertEquals(items.stream().map(i -> (Long) i.get("id")).toList(), flat);
    }
}
