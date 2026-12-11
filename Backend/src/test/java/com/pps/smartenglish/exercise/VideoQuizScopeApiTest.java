package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.exercise.repository.VideoProgressRepository;
import com.pps.smartenglish.exercise.service.AttemptPass;
import com.pps.smartenglish.lms.repository.UnitGateRepository;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester D-202, D-159: quiz video chỉ gồm câu CHOICE_ONE/CHOICE_MANY trong nhóm có video. Câu chọn ngoài nhóm video, TRUE_FALSE trong
 * nhóm video và câu Video phản xạ (SPEAKING-like) không bị gom vào quiz; Java (VideoQuizService) và SQL (AttemptPass, VideoProgress,
 * UnitGate) cho cùng kết quả. Sửa nhóm thêm video sau khi đã có lượt đạt không được làm mất tiến độ cũ.
 */
class VideoQuizScopeApiTest extends ApiTestBase {

    @Autowired AttemptPass pass;
    @Autowired VideoProgressRepository progress;
    @Autowired UnitGateRepository gate;

    private static final String PASSWORD = "Password123!";
    private static final String YOUTUBE = "dQw4w9WgXcQ";

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private record Unit(long topic, long bank) {}

    private Unit unit() {
        long c = insert("courses", Map.of("slug", "vq-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long lv = insert("course_levels", Map.of("course_id", c, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        long t = insert("topics", Map.of("level_id", lv, "title", "Topic", "is_free_trial", true, "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", t, "title", "Bộ", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        return new Unit(t, bank);
    }

    private long videoGroup(long bank, int sort) {
        return insert("question_groups", Map.of("bank_id", bank, "sort_order", sort, "title", "Video", "video_youtube_id", YOUTUBE,
                "video_duration_sec", 100));
    }

    private long plainGroup(long bank, int sort) {
        return insert("question_groups", Map.of("bank_id", bank, "sort_order", sort, "title", "Đọc"));
    }

    private long question(long bank, Long group, String type, int sort, String variant, String payload, String key) {
        return jdbc.queryForObject("""
                insert into questions (bank_id, group_id, type, prompt, variant, payload, answer_key, sort_order)
                values (?, ?, ?, 'Câu', ?, cast(? as jsonb), cast(? as jsonb), ?) returning id
                """, Long.class, bank, group, type, variant, payload, key, sort);
    }

    private long choice(long q, String label, boolean right) {
        return insert("question_choices", Map.of("question_id", q, "label", label, "content", label, "is_correct", right));
    }

    private ResultActions post(String url, String token, Object body) throws Exception {
        return send(MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)), token);
    }

    private long start(long bank, String token) throws Exception {
        String body = post("/api/banks/" + bank + "/attempts", token, Map.of()).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private int done(Unit u, long userId) {
        return ((Number) gate.exerciseCounts(u.topic(), userId).get(0)[1]).intValue();
    }

    @Test
    void choiceOutsideVideoGroupsAndTrueFalseInsideOneAreNotVideoQuiz() throws Exception {
        var u = unit();
        long video = videoGroup(u.bank(), 1);
        long plain = plainGroup(u.bank(), 2);
        long tf = question(u.bank(), video, "TRUE_FALSE", 1, "TF", null, "{\"value\":\"TRUE\"}");
        long inPlain = question(u.bank(), plain, "CHOICE_ONE", 2, null, null, null);
        long plainRight = choice(inPlain, "A", true);
        choice(inPlain, "B", false);
        long loose = question(u.bank(), null, "CHOICE_MANY", 3, null, null, null);
        long looseRight = choice(loose, "A", true);
        choice(loose, "B", false);

        var student = register(newEmail(), PASSWORD);
        long attempt = start(u.bank(), student.accessToken());

        assertTrue(pass.trackedBanks(List.of(u.bank())).isEmpty(), "không có câu chọn trong nhóm video thì bộ không cần lượt đạt");
        send(get("/api/attempts/" + attempt + "/video-quiz"), student.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.groups").isEmpty());
        // nhóm video chỉ có TRUE_FALSE: không phải nhóm quiz
        post("/api/attempts/" + attempt + "/video-progress", student.accessToken(), Map.of("groupId", video, "position", 0))
                .andExpect(status().isNotFound());
        // câu chọn ngoài nhóm video vẫn kiểm tra từng câu như câu thường
        post("/api/attempts/" + attempt + "/questions/" + inPlain + "/check", student.accessToken(),
                Map.of("answer", Map.of("choiceId", plainRight))).andExpect(status().isOk());

        post("/api/attempts/" + attempt + "/submit", student.accessToken(), Map.of("answers", List.of(
                Map.of("questionId", tf, "answer", Map.of("value", "TRUE")),
                Map.of("questionId", inPlain, "answer", Map.of("choiceId", plainRight)),
                Map.of("questionId", loose, "answer", Map.of("choiceIds", List.of(looseRight)))))).andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(3.0));

        assertEquals(1, progress.passedAttempts(student.id(), u.bank()));
        assertEquals(1, done(u, student.id()));
    }

    @Test
    void reflexQuestionsInAVideoGroupAreNotPartOfTheQuiz() throws Exception {
        var u = unit();
        long mixed = videoGroup(u.bank(), 1);
        long reflexOnly = videoGroup(u.bank(), 2);
        long quiz = question(u.bank(), mixed, "CHOICE_ONE", 1, null, null, null);
        choice(quiz, "A", true);
        choice(quiz, "B", false);
        long reflex = question(u.bank(), mixed, "SPEAKING", 2, "VIDEO_SHORT", "{\"at\":50}", null);
        question(u.bank(), reflexOnly, "SPEAKING", 3, "VIDEO_CUE", "{\"at\":20,\"cue\":\"Talk\"}", null);

        var student = register(newEmail(), PASSWORD);
        long attempt = start(u.bank(), student.accessToken());

        assertEquals(java.util.Set.of(u.bank()), pass.trackedBanks(List.of(u.bank())));
        send(get("/api/attempts/" + attempt + "/video-quiz"), student.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.groups.length()").value(1))
                .andExpect(jsonPath("$.groups[0].groupId").value(mixed));
        post("/api/attempts/" + attempt + "/video-progress", student.accessToken(), Map.of("groupId", reflexOnly, "position", 0))
                .andExpect(status().isNotFound());

        // chưa xem: 409 trước khi xét câu; sau khi xem, đáp án cho câu phản xạ bị từ chối vì không thuộc quiz
        watchAll(attempt, mixed, student.accessToken());
        post("/api/attempts/" + attempt + "/groups/" + mixed + "/video-quiz", student.accessToken(), Map.of("answers", List.of(
                Map.of("questionId", quiz, "answer", Map.of("choiceId", 1)),
                Map.of("questionId", reflex, "answer", Map.of("choiceId", 1))))).andExpect(status().isBadRequest());
        assertEquals(0, progress.passedAttempts(student.id(), u.bank()));
    }

    /** Xem liền mạch từ đầu tới cuối (cách của VideoConnectiveApiTest): lùi mốc báo để mô phỏng thời gian thực. */
    private void watchAll(long attempt, long group, String token) throws Exception {
        post("/api/attempts/" + attempt + "/video-progress", token, Map.of("groupId", group, "position", 0)).andExpect(status().isOk());
        for (double pos = 5; pos <= 100; pos += 5) {
            jdbc.update("update attempt_video_groups set first_report_at = current_timestamp - interval '1000 seconds',"
                    + " last_report_at = current_timestamp - interval '5 seconds' where attempt_id = ?", attempt);
            post("/api/attempts/" + attempt + "/video-progress", token, Map.of("groupId", group, "position", pos))
                    .andExpect(status().isOk());
        }
    }

    /**
     * Trước D-202 câu chọn thường không đổi nghĩa khi nhóm có video. Nay chỉ cần thêm video vào nhóm là câu thành quiz: lượt đã nộp
     * (không có attempt_video_groups) không được vì thế mà mất trạng thái hoàn thành: chặn sửa nhóm (409 has_submissions).
     */
    @Test
    void addingAVideoToAGroupWithSubmittedChoiceQuestionsDoesNotUndoPastProgress() throws Exception {
        var u = unit();
        long group = plainGroup(u.bank(), 1);
        long q = question(u.bank(), group, "CHOICE_ONE", 1, null, null, null);
        long right = choice(q, "A", true);
        choice(q, "B", false);
        var student = register(newEmail(), PASSWORD);
        long attempt = start(u.bank(), student.accessToken());
        post("/api/attempts/" + attempt + "/submit", student.accessToken(), Map.of("answers", List.of(
                Map.of("questionId", q, "answer", Map.of("choiceId", right))))).andExpect(status().isOk());
        assertEquals(1, done(u, student.id()));
        assertEquals(Map.of(attempt, true), pass.passed(List.of(attempt)));

        var admin = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", admin.id());
        var adminToken = login(admin.email(), PASSWORD).accessToken();
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + group).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("videoYoutube", YOUTUBE, "videoDurationSec", 100))), adminToken)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("has_submissions"));
        assertEquals(1, done(u, student.id()));
        assertEquals(Map.of(attempt, true), pass.passed(List.of(attempt)));

        // chuyển câu đã có bài nộp sang nhóm có video cũng đổi nghĩa quiz: bị chặn
        long video = videoGroup(u.bank(), 2);
        send(MockMvcRequestBuilders.patch("/api/admin/cms/questions/" + q).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("groupId", video))), adminToken)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("has_submissions"));
        // thay video bằng video khác (nhóm đã có video, chưa ai nộp) vẫn được
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + video).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("videoYoutube", "9bZkp7q19f0"))), adminToken).andExpect(status().isOk());
    }
}
