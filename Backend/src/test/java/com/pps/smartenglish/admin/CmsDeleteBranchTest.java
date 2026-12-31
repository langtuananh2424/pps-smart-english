package com.pps.smartenglish.admin;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** FR-ADM-01/02: xóa cả nhánh nội dung trong một transaction, chặn khi có dữ liệu học viên, xem trước xóa. */
class CmsDeleteBranchTest extends ApiTestBase {

    private static final String CMS = "/api/admin/cms";

    private static MockHttpServletRequestBuilder post(String url) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url);
    }

    private Account admin() throws Exception {
        var u = register(newEmail(), "Password123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        return login(u.email(), "Password123!");
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account a, Object body) throws Exception {
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        req.header("Accept-Language", "vi"); // các kiểm chứng câu chặn xóa so bản tiếng Việt
        return send(req, a.accessToken());
    }

    private long idOf(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private long course(Account a) throws Exception {
        return idOf(call(post(CMS + "/courses"), a, Map.of("slug", "del-" + UUID.randomUUID().toString().substring(0, 12),
                "title", "Khóa", "targetType", "IELTS")).andExpect(status().isCreated()));
    }

    private long level(Account a, long courseId, String code) throws Exception {
        return idOf(call(post(CMS + "/courses/" + courseId + "/levels"), a, Map.of("code", code, "title", "L " + code)).andExpect(status().isCreated()));
    }

    private long topic(Account a, long levelId) throws Exception {
        return idOf(call(post(CMS + "/levels/" + levelId + "/topics"), a, Map.of("title", "Chủ đề")).andExpect(status().isCreated()));
    }

    private long lesson(Account a, long topicId) throws Exception {
        return idOf(call(post(CMS + "/topics/" + topicId + "/lessons"), a,
                Map.of("type", "VOCABULARY", "title", "Bài", "durationSec", 120, "videoRef", "dQw4w9WgXcQ")).andExpect(status().isCreated()));
    }

    private long bank(long topicId, Long lessonId) {
        var row = new java.util.HashMap<String, Object>(Map.of("topic_id", topicId, "title", "Bộ"));
        if (lessonId != null) {
            row.put("lesson_id", lessonId);
        }
        return new SimpleJdbcInsert(jdbc).withTableName("question_banks").usingGeneratedKeyColumns("id")
                .usingColumns("topic_id", "lesson_id", "title").executeAndReturnKey(row).longValue();
    }

    private long question(long bankId, Long groupId) {
        var row = new java.util.HashMap<String, Object>(Map.of("bank_id", bankId, "type", "CHOICE_ONE", "prompt", "Q"));
        if (groupId != null) {
            row.put("group_id", groupId);
        }
        long q = new SimpleJdbcInsert(jdbc).withTableName("questions").usingGeneratedKeyColumns("id")
                .usingColumns("bank_id", "type", "prompt", "group_id").executeAndReturnKey(row).longValue();
        jdbc.update("insert into question_choices (question_id, label, content, is_correct) values (?, 'A', 'a', true)", q);
        return q;
    }

    /** Cây đầy đủ: bộ gắn bài, bộ đã gỡ khỏi bài, nhóm câu, lô nhập, luật nghe ép, bài thi khóa và kiểm tra chương. */
    private record Tree(long course, long level, long topic, long lesson, long bankOnLesson, long bankDetached, long group, long q1) {}

    private Tree tree(Account a) throws Exception {
        long c = course(a);
        long lv = level(a, c, "A1");
        long tp = topic(a, lv);
        long ls = lesson(a, tp);
        long b1 = bank(tp, ls);
        long b2 = bank(tp, null);
        long group = new SimpleJdbcInsert(jdbc).withTableName("question_groups").usingGeneratedKeyColumns("id")
                .usingColumns("bank_id", "title", "sort_order").executeAndReturnKey(Map.of("bank_id", b2, "title", "G", "sort_order", 0)).longValue();
        long q1 = question(b1, null);
        question(b1, null);
        question(b2, group);
        jdbc.update("insert into import_batches (bank_id, user_id, source, question_count) values (?, ?, 'PASTE', 1)", b1, a.id());
        jdbc.update("insert into forced_listening_rules (scope_key, bank_id, play_limit, pass_pct_total, hint_every_n, wrong_threshold)"
                + " values (?, ?, 2, 50, 3, 3)", "B:" + b1, b1);
        jdbc.update("update courses set exam_bank_id = ? where id = ?", b2, c);
        jdbc.update("update topics set chapter_test_bank_id = ? where id = ?", b1, tp);
        return new Tree(c, lv, tp, ls, b1, b2, group, q1);
    }

    @Test
    void deletingACourseRemovesTheWholeBranchAndAudits() throws Exception {
        var admin = admin();
        var t = tree(admin);
        var other = tree(admin); // nhánh khác không bị đụng

        call(delete(CMS + "/courses/" + t.course), admin, null).andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from courses where id = ?", t.course));
        assertEquals(0, count("select count(*) from course_levels where id = ?", t.level));
        assertEquals(0, count("select count(*) from topics where id = ?", t.topic));
        assertEquals(0, count("select count(*) from lessons where id = ?", t.lesson));
        assertEquals(0, count("select count(*) from question_banks where id in (?, ?)", t.bankOnLesson, t.bankDetached));
        assertEquals(0, count("select count(*) from questions where bank_id in (?, ?)", t.bankOnLesson, t.bankDetached));
        assertEquals(0, count("select count(*) from question_choices where question_id = ?", t.q1));
        assertEquals(0, count("select count(*) from question_groups where id = ?", t.group));
        assertEquals(0, count("select count(*) from import_batches where bank_id = ?", t.bankOnLesson));
        assertEquals(0, count("select count(*) from forced_listening_rules where bank_id = ?", t.bankOnLesson));
        assertEquals(1, count("select count(*) from courses where id = ?", other.course));
        assertEquals(3, count("select count(*) from questions where bank_id in (?, ?)", other.bankOnLesson, other.bankDetached));

        assertEquals(1, count("select count(*) from audit_logs where action = 'DELETE' and target_type = 'COURSE' and target_id = ?",
                String.valueOf(t.course)));
        var before = jdbc.queryForObject("select before_value from audit_logs where action = 'DELETE' and target_type = 'COURSE' and target_id = ?",
                String.class, String.valueOf(t.course));
        var node = json.readTree(before);
        assertEquals(3, node.at("/deleted/questions").asInt());
        assertEquals(2, node.at("/deleted/banks").asInt());
        assertEquals(t.course, node.at("/item/id").asLong());
    }

    @Test
    void deletingATopicOrLessonOrBankLeavesBanksOutsideTheBranch() throws Exception {
        var admin = admin();
        var t = tree(admin);
        long topic2 = topic(admin, t.level);
        long outside = bank(topic2, null);
        question(outside, null);
        jdbc.update("update courses set exam_bank_id = ? where id = ?", outside, t.course);

        call(delete(CMS + "/topics/" + t.topic), admin, null).andExpect(status().isNoContent());

        assertEquals(0, count("select count(*) from question_banks where id in (?, ?)", t.bankOnLesson, t.bankDetached));
        assertEquals(1, count("select count(*) from question_banks where id = ?", outside));
        assertEquals(1, count("select count(*) from questions where bank_id = ?", outside));
        assertEquals(outside, jdbc.queryForObject("select exam_bank_id from courses where id = ?", Long.class, t.course)); // không bị bỏ tham chiếu

        // xóa bộ là bài thi khóa: bỏ tham chiếu, khóa còn
        call(delete(CMS + "/banks/" + outside), admin, null).andExpect(status().isNoContent());
        assertEquals(1, count("select count(*) from courses where id = ? and exam_bank_id is null", t.course));
    }

    @Test
    void deletingALessonRemovesItsBanksButNotTheTopic() throws Exception {
        var admin = admin();
        var t = tree(admin);
        call(delete(CMS + "/lessons/" + t.lesson), admin, null).andExpect(status().isNoContent());
        assertEquals(0, count("select count(*) from question_banks where id = ?", t.bankOnLesson));
        assertEquals(1, count("select count(*) from question_banks where id = ?", t.bankDetached));
        assertEquals(1, count("select count(*) from topics where id = ? and chapter_test_bank_id is null", t.topic));
    }

    @Test
    void studentDataBlocksTheDeleteWithHasDependentsAndNothingIsRemoved() throws Exception {
        var admin = admin();
        var t = tree(admin);
        var student = register(newEmail(), "Password123!");
        jdbc.update("insert into user_course_enrollments (user_id, course_id, starts_at) values (?, ?, now())", student.id(), t.course);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id) values (?, ?)", student.id(), t.bankOnLesson);
        jdbc.update("insert into student_exercise_attempts (user_id, bank_id) values (?, ?)", student.id(), t.bankOnLesson);

        call(delete(CMS + "/courses/" + t.course), admin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("has_dependents"))
                .andExpect(jsonPath("$.error.message").value(containsString("1 học viên đăng ký")))
                .andExpect(jsonPath("$.error.message").value(containsString("2 lượt làm bài")))
                .andExpect(jsonPath("$.error.details.enrollments").value("1 học viên đăng ký"));
        call(delete(CMS + "/topics/" + t.topic), admin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("has_dependents"));
        call(delete(CMS + "/banks/" + t.bankOnLesson), admin, null).andExpect(status().isConflict());
        assertEquals(1, count("select count(*) from courses where id = ?", t.course));
        assertEquals(1, count("select count(*) from topics where id = ?", t.topic));
        assertEquals(3, count("select count(*) from questions where bank_id in (?, ?)", t.bankOnLesson, t.bankDetached));
        assertEquals(1, count("select count(*) from question_groups where id = ?", t.group));
        assertEquals(0, count("select count(*) from audit_logs where action = 'DELETE' and target_type = 'COURSE' and target_id = ?", String.valueOf(t.course)));
    }

    /** Bảng chỉ ghi lịch sử câu (chấm lại) mà không có lượt làm vẫn chặn xóa, cùng định nghĩa "đã dùng" với nhập lại và hoàn tác. */
    @Test
    void questionHistoryWithoutAttemptsStillBlocksTheDelete() throws Exception {
        var admin = admin();
        var t = tree(admin);
        jdbc.update("insert into regrade_runs (question_id, question_version, requested_by) values (?, 2, ?)", t.q1, admin.id());

        call(get(CMS + "/banks/" + t.bankOnLesson + "/delete-preview"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.blockers", hasSize(1))).andExpect(jsonPath("$.blockers[0]").value("1 câu hỏi đã có học viên dùng"));
        call(delete(CMS + "/banks/" + t.bankOnLesson), admin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("has_dependents"))
                .andExpect(jsonPath("$.error.details.usedQuestions").value("1 câu hỏi đã có học viên dùng"));
        assertEquals(1, count("select count(*) from questions where id = ?", t.q1));
        call(get(CMS + "/banks/" + t.bankDetached + "/delete-preview"), admin, null).andExpect(jsonPath("$.blockers", hasSize(0)));
    }

    @Test
    void previewReportsCountsAndBlockers() throws Exception {
        var admin = admin();
        var t = tree(admin);
        call(get(CMS + "/courses/" + t.course + "/delete-preview"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.levels").value(1)).andExpect(jsonPath("$.counts.topics").value(1))
                .andExpect(jsonPath("$.counts.lessons").value(1)).andExpect(jsonPath("$.counts.banks").value(2))
                .andExpect(jsonPath("$.counts.questions").value(3)).andExpect(jsonPath("$.blockers", hasSize(0)));
        call(get(CMS + "/lessons/" + t.lesson + "/delete-preview"), admin, null).andExpect(jsonPath("$.counts.banks").value(1))
                .andExpect(jsonPath("$.counts.questions").value(2)).andExpect(jsonPath("$.counts.levels").value(0));

        long user = register(newEmail(), "Password123!").id();
        jdbc.update("insert into lesson_progress (user_id, lesson_id) values (?, ?)", user, t.lesson);
        call(get(CMS + "/topics/" + t.topic + "/delete-preview"), admin, null).andExpect(jsonPath("$.blockers", hasSize(1)))
                .andExpect(jsonPath("$.blockers[0]").value("1 lượt học bài giảng"));
        call(get(CMS + "/banks/999999999/delete-preview"), admin, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("bank_not_found"));
        call(get(CMS + "/widgets/1/delete-preview"), admin, null).andExpect(status().isNotFound());
    }

    /** FR-AI-05: lượt luyện phát âm từ trong glossary của bài là lịch sử học viên, chặn xóa bài và nhánh chứa nó. */
    @Test
    void pronunciationPracticeOnAGlossaryWordBlocksDeletingTheLesson() throws Exception {
        var admin = admin();
        var t = tree(admin);
        long student = register(newEmail(), "Password123!").id();
        long g = new SimpleJdbcInsert(jdbc).withTableName("lesson_glossary").usingGeneratedKeyColumns("id")
                .usingColumns("lesson_id", "phrase", "phrase_key", "meaning_vi", "source", "phones")
                .executeAndReturnKey(Map.of("lesson_id", t.lesson, "phrase", "hello", "phrase_key", "hello", "meaning_vi", "xin chào",
                        "source", "MANUAL", "phones", "h ə l oʊ")).longValue();
        jdbc.update("insert into word_pronunciation_attempts (user_id, glossary_id, score) values (?, ?, 70)", student, g);

        call(get(CMS + "/lessons/" + t.lesson + "/delete-preview"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.blockers", hasSize(1))).andExpect(jsonPath("$.blockers[0]").value("1 lượt luyện phát âm từ"));
        call(delete(CMS + "/lessons/" + t.lesson), admin, null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("has_dependents"))
                .andExpect(jsonPath("$.error.details.pronunciation").value("1 lượt luyện phát âm từ"));
        call(delete(CMS + "/courses/" + t.course), admin, null).andExpect(status().isConflict());
        assertEquals(1, count("select count(*) from lessons where id = ?", t.lesson));
        assertEquals(1, count("select count(*) from word_pronunciation_attempts where glossary_id = ?", g));
    }
}
