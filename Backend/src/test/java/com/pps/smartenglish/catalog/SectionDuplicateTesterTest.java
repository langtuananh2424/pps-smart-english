package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.catalog.service.SectionContentCopier;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.support.TransactionTemplate;

/** Tester (FR-LMS-06, D-232, #183): nhân bản phần khi đồng thời, gọi lặp, phân quyền, đầu vào lạ và phần lớn. */
class SectionDuplicateTesterTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired DataSource dataSource;

    private Account editor;
    private long course;
    private long level;
    private long topic;
    private long section;
    private long bank;

    @BeforeEach
    void setUp() throws Exception {
        editor = withRole("EDITOR");
        course = insert("courses", Map.of("slug", "dup-t-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = newTopic();
        section = insert("topic_sections", Map.of("topic_id", topic, "title", "Nguồn"));
        insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", "PUBLISHED", "section_id", section));
        bank = insert("question_banks", Map.of("topic_id", topic, "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE",
                "section_id", section, "sort_order", 1));
        long group = insert("question_groups", Map.of("bank_id", bank, "sort_order", 0, "title", "Nhóm gốc"));
        for (int i = 0; i < 3; i++) {
            long q = insert("questions", Map.of("bank_id", bank, "group_id", group, "type", "CHOICE_ONE", "prompt", "Câu " + i, "sort_order", i));
            insert("question_choices", Map.of("question_id", q, "label", "A", "content", "Sai " + i, "is_correct", false));
            insert("question_choices", Map.of("question_id", q, "label", "B", "content", "Đúng " + i, "is_correct", true));
        }
    }

    private long newTopic() {
        return insert("topics", Map.of("level_id", level, "title", "Unit", "is_free_trial", false, "status", "PUBLISHED"));
    }

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ? on conflict do nothing", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    private static String url(long topicId, Object sectionId) {
        return CMS + "/topics/" + topicId + "/sections/" + sectionId + "/duplicate";
    }

    private ResultActions dup(Account who, long topicId, long sectionId, int version) throws Exception {
        return postJson(url(topicId, sectionId), who, Map.of("version", version));
    }

    private ResultActions dupRaw(String body) throws Exception {
        return send(MockMvcRequestBuilders.post(url(topic, section)).contentType(MediaType.APPLICATION_JSON).content(body), editor.accessToken());
    }

    private int putOneSection(int version, List<Map<String, Object>> items) throws Exception {
        var body = Map.of("version", version, "sections", List.of(Map.of("id", section, "title", "Đã lưu", "items", items)), "unsectioned", List.of());
        return send(MockMvcRequestBuilders.put(CMS + "/topics/" + topic + "/layout").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)), editor.accessToken()).andReturn().getResponse().getStatus();
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private int sections() {
        return count("select count(*) from topic_sections where topic_id = ?", topic);
    }

    private int version() {
        return count("select layout_version from topics where id = ?", topic);
    }

    private int items(String where, long id) {
        return count("select (select count(*) from lessons where " + where + " = ?) + (select count(*) from question_banks where " + where + " = ?)", id, id);
    }

    /** Nội dung của các bộ trong phần, không có id: hai phần giống nhau thì chuỗi bằng nhau. */
    private String content(long sectionId) {
        return jdbc.queryForObject("""
                select coalesce(string_agg(concat_ws('|', b.title, coalesce(g.title, '(mất nhóm)'), q.sort_order, q.prompt, c.label, c.content, c.is_correct), E'\\n'
                         order by b.sort_order, q.sort_order, c.label), '')
                  from question_banks b left join questions q on q.bank_id = b.id and q.archived_at is null
                  left join question_groups g on g.id = q.group_id and g.bank_id = b.id
                  left join question_choices c on c.question_id = q.id where b.section_id = ?
                """, String.class, sectionId);
    }

    private static List<Integer> both(Callable<Integer> a, Callable<Integer> b) throws Exception {
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var calls = List.of(a, b).stream().map(c -> pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return c.call();
            })).toList();
            return List.of(calls.get(0).get(60, TimeUnit.SECONDS), calls.get(1).get(60, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- 1. đồng thời ----

    @Test
    void twoParallelDuplicatesWithTheSameVersionMakeExactlyOneCopy() throws Exception {
        String original = content(section);
        for (int round = 0; round < 10; round++) {
            int version = round;
            Callable<Integer> call = () -> dup(editor, topic, section, version).andReturn().getResponse().getStatus();
            assertEquals(List.of(201, 409), both(call, call).stream().sorted().toList(), "vòng " + round);
            assertEquals(round + 2, sections());
            assertEquals(round + 1, version());
            assertEquals(2 * (round + 2), items("topic_id", topic));
        }
        for (long s : jdbc.queryForList("select id from topic_sections where topic_id = ?", Long.class, topic)) {
            assertEquals(original, content(s));
        }
    }

    @Test
    void duplicateRacingALayoutSaveLetsExactlyOneThrough() throws Exception {
        for (int round = 0; round < 8; round++) {
            int version = version();
            List<Map<String, Object>> refs = new ArrayList<>(); // PUT dồn mọi mục về phần nguồn
            jdbc.queryForList("select id from lessons where topic_id = ?", Long.class, topic).forEach(i -> refs.add(Map.of("kind", "LESSON", "id", i)));
            jdbc.queryForList("select id from question_banks where topic_id = ?", Long.class, topic).forEach(i -> refs.add(Map.of("kind", "BANK", "id", i)));
            int before = sections();
            int inSource = items("section_id", section);
            var codes = both(() -> dup(editor, topic, section, version).andReturn().getResponse().getStatus(), () -> putOneSection(version, refs));
            boolean copied = codes.get(0) == 201;
            assertEquals(copied ? List.of(201, 409) : List.of(409, 200), codes, "vòng " + round);
            assertEquals(copied ? before + 1 : 1, sections());
            assertEquals(version + 1, version());
            assertEquals(refs.size() + (copied ? inSource : 0), items("topic_id", topic));
        }
    }

    // ---- 2. gọi lặp trên cùng kết nối ----

    /** pgjdbc chuyển sang prepared statement phía server từ lần thứ 5; bảng tạm bị xóa rồi tạo lại giữa các lần. */
    @Test
    void fifteenCopiesOnOneConnectionAllKeepTheContent() throws Exception {
        String original = content(section);
        try (Connection c = dataSource.getConnection()) {
            var one = new SingleConnectionDataSource(c, true);
            var onOne = new JdbcTemplate(one);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(one));
            for (int i = 0; i < 15; i++) {
                long dst = insert("topic_sections", Map.of("topic_id", topic, "title", "Đích " + i));
                var copied = tx.execute(s -> new SectionContentCopier(onOne).copy(topic, section, dst));
                assertEquals(new SectionContentCopier.Copied(1, 1, 1, 3), copied, "lần " + i);
                assertEquals(original, content(dst), "lần " + i);
            }
            // copier gọi jdbc.update(String) nên pgjdbc dùng Statement thường, không có prepared statement phía server để vỡ
            assertEquals(0, onOne.queryForObject("select count(*) from pg_prepared_statements where statement like '%section_copy_map%'", Integer.class));
        }
    }

    @Test
    void copyingACopyTwentyTimesKeepsTheContentAndTheTitleLimit() throws Exception {
        String original = content(section);
        long src = section;
        for (int i = 0; i < 20; i++) {
            var node = read(dup(editor, topic, src, i).andExpect(status().isCreated())).at("/sections/" + (i + 1));
            src = node.get("id").asLong();
            String title = node.get("title").asText();
            assertTrue(title.startsWith("Nguồn (bản sao)") && title.endsWith(" (bản sao)") && title.length() <= 200, title);
            assertEquals(original, content(src), "đời " + i);
        }
        assertEquals(21, sections());
    }

    // ---- 3. sửa nội dung khi đang chép ----

    /**
     * Người khác thêm nhóm kèm câu (như một lô nhập) và commit đúng lúc đang chép. Khóa bảng chỉ để dừng lệnh chép ở giữa một
     * cách chắc chắn: nhóm đã ánh xạ, câu chưa. Bản sao phải là nội dung trước hoặc sau khi thêm, không có câu mất nhóm.
     */
    @Test
    void contentAddedWhileCopyingNeverProducesQuestionsWithoutTheirGroup() throws Exception {
        String before = content(section);
        long copy = duplicateWhile("questions", other -> {
            Long g = other.queryForObject("insert into question_groups (bank_id, sort_order, title) values (?, 5, 'Nhóm mới') returning id", Long.class, bank);
            other.update("insert into questions (bank_id, group_id, type, prompt, sort_order) values (?, ?, 'CHOICE_ONE', 'Câu mới', 9)", bank, g);
        });
        assertWhole(before, copy);
    }

    /** Sửa đề và lựa chọn trong một transaction: bản sao không được ghép đề cũ với lựa chọn mới. */
    @Test
    void questionEditedWhileCopyingIsCopiedAsAWhole() throws Exception {
        String before = content(section);
        long copy = duplicateWhile("question_choices", other -> {
            other.update("update questions set prompt = 'Đề mới' where bank_id = ? and sort_order = 0", bank);
            other.update("update question_choices set content = 'Lựa chọn mới ' || label, is_correct = not is_correct"
                    + " where question_id = (select id from questions where bank_id = ? and sort_order = 0)", bank);
        });
        assertWhole(before, copy);
    }

    private void assertWhole(String before, long copy) {
        String got = content(copy);
        assertTrue(got.equals(before) || got.equals(content(section)), "bản sao trộn nội dung cũ và mới:\n" + got);
    }

    /** Nhân bản thật qua HTTP, bị chặn ở bảng blockOn cho tới khi transaction sửa nội dung commit. Trả id phần mới. */
    private long duplicateWhile(String blockOn, Consumer<JdbcTemplate> edit) throws Exception {
        CompletableFuture<JsonNode> call;
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                var other = new JdbcTemplate(new SingleConnectionDataSource(c, true));
                edit.accept(other);
                other.execute("lock table " + blockOn + " in access exclusive mode");
                call = CompletableFuture.supplyAsync(() -> {
                    try {
                        return read(dup(editor, topic, section, 0).andExpect(status().isCreated()));
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                });
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
                while (count("select count(*) from pg_locks where not granted") == 0) {
                    assertTrue(System.nanoTime() < deadline && !call.isDone(), "nhân bản phải đang chờ khóa");
                    Thread.sleep(20);
                }
                c.commit();
            } finally {
                c.rollback();
                c.setAutoCommit(true);
            }
        }
        return call.get(30, TimeUnit.SECONDS).at("/sections/1/id").asLong();
    }

    // ---- 4. phân quyền và đầu vào ----

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "TEACHER", "ASSISTANT", "TRAINING_MANAGER", "SUPPORT", "ACCOUNTANT", "DIRECTOR"})
    void rolesWithoutCmsContentCannotDuplicate(String role) throws Exception {
        dup(withRole(role), topic, section, 0).andExpect(status().isForbidden());
        assertEquals(1, sections());
    }

    @Test
    void anonymousAndForgedTokensGet401() throws Exception {
        dup(null, topic, section, 0).andExpect(status().isUnauthorized());
        String t = editor.accessToken();
        send(MockMvcRequestBuilders.post(url(topic, section)).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"),
                t.substring(0, t.lastIndexOf('.') + 1) + "AAAA").andExpect(status().isUnauthorized());
        assertEquals(1, sections());
    }

    @Test
    void sectionOfAnotherTopicLooksLikeAnUnknownOne() throws Exception {
        long other = newTopic();
        long foreign = insert("topic_sections", Map.of("topic_id", other, "title", "Phần bí mật"));
        var a = (ObjectNode) read(dup(editor, topic, foreign, 0).andExpect(status().isNotFound())).get("error");
        var b = (ObjectNode) read(dup(editor, topic, 999_999_999L, 0).andExpect(status().isNotFound())).get("error");
        a.remove("requestId");
        b.remove("requestId");
        assertEquals(b, a);
        assertEquals(1, count("select count(*) from topic_sections where topic_id = ?", other));
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', value = {
        "``;400", "{};400", "null;400", "[];400", "{bad;400", "{\"version\":null};400", "{\"version\":\"abc\"};400", "{\"version\":99999999999};400",
        "{\"version\":{}};400", "{\"version\":-1};409", "{\"version\":2147483647};409"})
    void oddBodiesAreClientErrorsWithoutWrites(String body, int expected) throws Exception {
        dupRaw(body).andExpect(status().is(expected)).andExpect(jsonPath("$.error.code").exists());
        assertEquals(1, sections());
        assertEquals(0, version());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "-1", "0", "1.5", "99999999999999999999", "1%20or%201=1"})
    void oddSectionIdsAreNotFound(String id) throws Exception {
        send(MockMvcRequestBuilders.post(URI.create(url(topic, id))).contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"),
                editor.accessToken()).andExpect(status().isNotFound());
        assertEquals(1, sections());
    }

    @Test
    void extraBodyFieldsCannotPublishOrMoveTheCopy() throws Exception {
        long other = newTopic();
        var res = read(dupRaw("{\"version\":0,\"status\":\"PUBLISHED\",\"topicId\":" + other + ",\"title\":\"Chiếm\"}").andExpect(status().isCreated()));
        assertEquals("Nguồn (bản sao)", res.at("/sections/1/title").asText());
        assertEquals(0, count("select count(*) from topic_sections where topic_id = ?", other));
        assertEquals(1, count("select count(*) from question_banks where topic_id = ? and status = 'DRAFT'", topic));
        assertEquals(1, count("select count(*) from lessons where topic_id = ? and status = 'DRAFT'", topic));
    }

    // ---- 5. phần lớn ----

    /** 100 mục, 2.000 câu, 8.000 lựa chọn, 2.000 gợi ý, phụ đề 50 KB mỗi bài. Nginx chờ mặc định 60 giây; ở đây yêu cầu dưới 15 giây. */
    @Test
    void hundredItemsAndTwoThousandQuestionsCopyWellUnderTheProxyTimeout() throws Exception {
        long t = newTopic();
        long s = insert("topic_sections", Map.of("topic_id", t, "title", "Lớn"));
        jdbc.update("insert into lessons (topic_id, section_id, type, title, status, sort_order) select ?, ?, 'VOCABULARY', 'L' || i, 'PUBLISHED', i"
                + " from generate_series(0, 49) i", t, s);
        jdbc.update("insert into lesson_subtitles (lesson_id, lang, content, cue_count) select id, 'en', repeat('x', 50000), 1 from lessons where section_id = ?", s);
        jdbc.update("insert into question_banks (topic_id, section_id, title, is_trial, status, mode, sort_order) select ?, ?, 'B' || i, false, 'PUBLISHED',"
                + " 'PRACTICE', i + 50 from generate_series(0, 49) i", t, s);
        jdbc.update("insert into question_groups (bank_id, sort_order, title, passage_html) select id, 0, 'G', repeat('p', 5000) from question_banks where section_id = ?", s);
        jdbc.update("insert into questions (bank_id, group_id, type, prompt, sort_order, external_key) select g.bank_id, g.id, 'CHOICE_ONE', 'Câu ' || i, i, 'Q' || i"
                + " from question_groups g join question_banks b on b.id = g.bank_id cross join generate_series(1, 40) i where b.section_id = ?", s);
        String qs = "(select q.id from questions q join question_banks b on b.id = q.bank_id where b.section_id = ?)";
        jdbc.update("insert into question_choices (question_id, label, content, is_correct) select q.id, chr(65 + i), 'c' || i, i = 0 from " + qs
                + " q cross join generate_series(0, 3) i", s);
        jdbc.update("insert into question_hints (question_id, sort_order, content) select q.id, 0, 'Gợi ý' from " + qs + " q", s);

        var times = new ArrayList<Long>();
        long copy = 0;
        for (int i = 0; i < 4; i++) { // 100 + 4 x 100 = đúng trần 500 mục
            long start = System.nanoTime();
            copy = read(dup(editor, t, s, i).andExpect(status().isCreated())).at("/sections/1/id").asLong();
            times.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
        System.out.println("DUPLICATE_LARGE_MS " + times);
        assertEquals(2000, count("select count(*) from " + qs + " x", copy));
        assertEquals(8000, count("select count(*) from question_choices where question_id in " + qs, copy));
        assertEquals(content(s), content(copy));
        assertTrue(times.stream().allMatch(ms -> ms < 15_000), times::toString);
        dup(editor, t, s, 4).andExpect(status().isBadRequest());
        long start = System.nanoTime();
        getJson(CMS + "/courses/" + course, editor).andExpect(status().isOk());
        System.out.println("TREE_500_ITEMS_MS " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
    }
}
