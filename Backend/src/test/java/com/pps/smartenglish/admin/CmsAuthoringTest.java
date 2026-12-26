package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.ApiTestBase;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CmsAuthoringTest extends ApiTestBase {

    private static final String CMS = "/api/admin/cms";
    private static final Map<String, Object> QUESTION = Map.of("type", "CHOICE_ONE", "prompt", "Protected exam prompt",
            "choices", List.of(Map.of("label", "A", "content", "Correct choice", "isCorrect", true),
                               Map.of("label", "B", "content", "Distractor", "isCorrect", false)));

    private String admin;
    private long course;
    private long level;
    private long topic;

    @BeforeEach
    void createCourseTree() throws Exception {
        admin = actor("ADMIN");
        course = create(admin, "/courses", Map.of("slug", "authoring-" + UUID.randomUUID(), "title", "Course", "targetType", "IELTS"));
        level = create(admin, "/courses/" + course + "/levels", Map.of("code", "L1", "title", "Level"));
        topic = create(admin, "/levels/" + level + "/topics", Map.of("title", "Topic"));
    }

    @Test
    void teachersAndTrainingManagersCanAuthorAndPublish() throws Exception {
        for (String role : List.of("TEACHER", "TRAINING_MANAGER")) {
            var actor = actor(role);
            long lesson = create(actor, "/topics/" + topic + "/lessons", Map.of("type", "VOCABULARY", "title", "Lesson",
                    "videoRef", "dQw4w9WgXcQ", "durationSec", 120));
            call(actor, HttpMethod.POST, "/lessons/" + lesson + "/publish", null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
            long bank = bank(actor, "PRACTICE");
            create(actor, "/banks/" + bank + "/questions", QUESTION);
            call(actor, HttpMethod.POST, "/banks/" + bank + "/publish", null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
            call(actor, HttpMethod.DELETE, "/banks/" + bank, null).andExpect(status().isConflict());
            call(actor, HttpMethod.POST, "/banks/" + bank + "/unpublish", null).andExpect(status().isOk());
            call(actor, HttpMethod.DELETE, "/banks/" + bank, null).andExpect(status().isConflict());
            call(actor, HttpMethod.DELETE, "/lessons/" + lesson, null).andExpect(status().isConflict());
            long draft = bank(actor, "PRACTICE");
            call(actor, HttpMethod.DELETE, "/banks/" + draft, null).andExpect(status().isNoContent());
        }
        String assistant = actor("ASSISTANT");
        call(assistant, HttpMethod.GET, "/courses", null).andExpect(status().isForbidden());
        call(assistant, HttpMethod.POST, "/topics/" + topic + "/lessons", Map.of("type", "VOCABULARY", "title", "Lesson"))
                .andExpect(status().isForbidden());

        Account revoked = staff("TEACHER");
        jdbc.update("""
                insert into user_permission_overrides (user_id, permission_id, effect)
                select ?, id, 'REVOKE' from permissions where code = 'cms.content'
                """, revoked.id());
        call(revoked.accessToken(), HttpMethod.GET, "/courses", null).andExpect(status().isForbidden());
    }

    /** D-260: chỉ cms.manage bật/tắt học thử; chủ đề đầu khóa trong setUp đang là học thử. */
    @Test
    void onlyManagersToggleFreeTrial() throws Exception {
        String teacher = actor("TEACHER");
        String editor = actor("EDITOR");
        long other = create(teacher, "/levels/" + level + "/topics", Map.of("title", "Other", "isFreeTrial", false));
        call(teacher, HttpMethod.POST, "/levels/" + level + "/topics", Map.of("title", "Free", "isFreeTrial", true))
                .andExpect(status().isForbidden());
        call(teacher, HttpMethod.PATCH, "/topics/" + other, Map.of("isFreeTrial", true)).andExpect(status().isForbidden());
        call(teacher, HttpMethod.PATCH, "/topics/" + topic, Map.of("isFreeTrial", false)).andExpect(status().isForbidden());
        call(teacher, HttpMethod.PATCH, "/topics/" + topic, Map.of("title", "Renamed", "isFreeTrial", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isFreeTrial").value(true));
        call(editor, HttpMethod.PATCH, "/topics/" + other, Map.of("isFreeTrial", true))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isFreeTrial").value(true));
    }

    /** D-260: người thiếu cms.manage không mở nội dung miễn phí bằng cờ isTrial, nhân bản hay mặc định của chủ đề đầu. */
    @Test
    void onlyManagersMakeBanksTrial() throws Exception {
        String teacher = actor("TEACHER");
        String editor = actor("EDITOR");
        String banks = "/topics/" + topic + "/banks";
        call(teacher, HttpMethod.POST, banks, Map.of("title", "Free", "isTrial", true)).andExpect(status().isForbidden());
        call(teacher, HttpMethod.POST, "/practice-sets",
                Map.of("title", "Free", "skill", "READING", "courseIds", List.of(course), "isTrial", true)).andExpect(status().isForbidden());
        assertEquals(0, count("select count(*) from question_banks where title = 'Free' and topic_id = ?", topic));
        long plain = create(teacher, banks, Map.of("title", "Plain", "isTrial", false));
        long set = create(teacher, "/practice-sets", Map.of("title", "Set", "skill", "READING", "courseIds", List.of(course)));
        for (String path : List.of("/banks/" + plain, "/practice-sets/" + set)) {
            call(teacher, HttpMethod.PATCH, path, Map.of("isTrial", true)).andExpect(status().isForbidden());
            call(teacher, HttpMethod.PATCH, path, Map.of("isTrial", false)).andExpect(status().isOk());
            call(editor, HttpMethod.PATCH, path, Map.of("isTrial", true)).andExpect(status().isOk());
            call(teacher, HttpMethod.PATCH, path, Map.of("title", "Renamed", "isTrial", true)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.isTrial").value(true));
            call(teacher, HttpMethod.PATCH, path, Map.of("isTrial", false)).andExpect(status().isForbidden());
        }
        create(editor, banks, Map.of("title", "Editor trial", "isTrial", true));
    }

    @Test
    void duplicatingBySomeoneWithoutManageDropsTheTrialFlag() throws Exception {
        long section = jdbc.queryForObject("insert into topic_sections (topic_id, title, sort_order) values (?, 'S', 0) returning id",
                Long.class, topic);
        long source = create(admin, "/topics/" + topic + "/banks", Map.of("title", "Trial", "isTrial", true));
        jdbc.update("update question_banks set section_id = ? where id = ?", section, source);
        String trials = "select count(*) from question_banks where topic_id = ? and is_trial";
        for (var expected : Map.of("TEACHER", 1, "EDITOR", 2).entrySet().stream().sorted(Map.Entry.comparingByKey(java.util.Comparator.reverseOrder())).toList()) {
            int version = count("select layout_version from topics where id = ?", topic);
            call(actor(expected.getKey()), HttpMethod.POST, "/topics/" + topic + "/sections/" + section + "/duplicate",
                    Map.of("version", version)).andExpect(status().isCreated());
            assertEquals(expected.getValue().intValue(), count(trials, topic), expected.getKey());
        }
    }

    /** D-57 chỉ tự bật học thử cho chủ đề đầu khi người tạo có cms.manage. */
    @Test
    void firstTopicDefaultsToTrialOnlyForManagers() throws Exception {
        for (var entry : Map.of("TEACHER", false, "EDITOR", true).entrySet()) {
            long c = create(admin, "/courses", Map.of("slug", "first-" + UUID.randomUUID(), "title", "Course", "targetType", "IELTS"));
            long l = create(admin, "/courses/" + c + "/levels", Map.of("code", "L1", "title", "Level"));
            call(actor(entry.getKey()), HttpMethod.POST, "/levels/" + l + "/topics", Map.of("title", "First"))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.isFreeTrial").value(entry.getValue()));
        }
    }

    @Test
    void examsStayOutOfEverySharedCmsEntryPoint() throws Exception {
        String teacher = actor("TEACHER");
        String editor = actor("EDITOR");
        long practice = bank(teacher, "PRACTICE");
        long exam = bank(editor, "EXAM");
        long placement = create(admin, "/placement/banks", Map.of("title", "Placement", "timeLimitSec", 120));
        long question = create(editor, "/banks/" + exam + "/questions", QUESTION);
        long group = create(editor, "/banks/" + exam + "/groups", Map.of("title", "Exam part"));
        long hint = create(editor, "/questions/" + question + "/hints", Map.of("content", "Protected hint"));
        long faq = create(editor, "/banks/" + exam + "/faqs", Map.of("question", "Protected FAQ", "answer", "Protected answer"));
        long batch = jdbc.queryForObject("""
                insert into import_batches (bank_id, user_id, source, status, question_count)
                select ?, id, 'PASTE', 'APPLIED', 0 from users order by id limit 1 returning id
                """, Long.class, exam);

        for (long hidden : List.of(exam, placement)) {
            String p = "/banks/" + hidden;
            for (String suffix : List.of("", "/delete-preview", "/forced-listening", "/faqs", "/imports", "/export.xlsx")) {
                notFound(call(teacher, HttpMethod.GET, p + suffix, null));
            }
            for (String suffix : List.of("/publish", "/unpublish", "/imports", "/questions", "/groups", "/faqs")) {
                Object input = switch (suffix) {
                    case "/questions" -> QUESTION;
                    case "/faqs" -> Map.of("question", "Q", "answer", "A");
                    case "/groups" -> Map.of("title", "Group");
                    case "/imports" -> Map.of("source", "PASTE");
                    default -> Map.of();
                };
                notFound(call(teacher, HttpMethod.POST, p + suffix, input));
            }
            notFound(call(teacher, HttpMethod.PATCH, p, Map.of("mode", "PRACTICE")));
            notFound(call(teacher, HttpMethod.DELETE, p, null));
            notFound(call(teacher, HttpMethod.PUT, p + "/forced-listening", Map.of()));
            notFound(send(multipart(CMS + p + "/imports/preview").param("text", "Question"), teacher));
            call(teacher, HttpMethod.GET, p + "/band-rules", null).andExpect(status().isForbidden());
        }

        notFound(call(teacher, HttpMethod.GET, "/questions/" + question + "/hints", null));
        notFound(call(teacher, HttpMethod.POST, "/questions/" + question + "/hints", Map.of("content", "Hint")));
        notFound(call(teacher, HttpMethod.PUT, "/questions/" + question + "/media", Map.of("items", List.of())));
        for (String p : List.of("/questions/" + question, "/groups/" + group, "/hints/" + hint, "/faqs/" + faq)) {
            notFound(call(teacher, HttpMethod.PATCH, p, Map.of()));
            notFound(call(teacher, HttpMethod.DELETE, p, null));
        }
        notFound(call(teacher, HttpMethod.POST, "/imports/" + batch + "/undo", null));

        call(teacher, HttpMethod.GET, "/banks?topicId=" + topic + "&page=1", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.data[0].id").value(practice));
        call(teacher, HttpMethod.GET, "/topics/" + topic + "/banks", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(practice));
        var counts = json.readTree(call(teacher, HttpMethod.GET, "/banks/counts", null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        for (var row : counts) {
            if (row.path("topicId").asLong() == topic) {
                assertEquals(1, row.path("total").asLong());
            }
        }

        call(teacher, HttpMethod.PATCH, "/banks/" + practice, Map.of("mode", "EXAM")).andExpect(status().isForbidden());
        call(teacher, HttpMethod.POST, "/topics/" + topic + "/banks", Map.of("title", "Exam", "mode", "EXAM"))
                .andExpect(status().isForbidden());
        call(teacher, HttpMethod.PATCH, "/topics/" + topic, Map.of("chapterTestBankId", exam)).andExpect(status().isForbidden());
        call(editor, HttpMethod.PATCH, "/topics/" + topic, Map.of("chapterTestBankId", exam)).andExpect(status().isOk());
        call(teacher, HttpMethod.GET, "/courses/" + course, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.levels[0].topics[0].topic.chapterTestBankId").doesNotExist());
        call(teacher, HttpMethod.DELETE, "/topics/" + topic, null).andExpect(status().isConflict());

        for (var author : List.of(editor, admin)) {
            call(author, HttpMethod.GET, "/banks/" + exam, null).andExpect(status().isOk())
                    .andExpect(jsonPath("$.questions[0].prompt").value("Protected exam prompt"));
            call(author, HttpMethod.GET, "/banks/" + placement, null).andExpect(status().isOk());
            call(author, HttpMethod.PATCH, "/courses/" + course, Map.of("title", "Updated")).andExpect(status().isOk());
        }
    }

    @Test
    void teacherKeepsLayoutAndDraftDeletionAroundExamContent() throws Exception {
        String teacher = actor("TEACHER");
        String editor = actor("EDITOR");
        long practice = bank(teacher, "PRACTICE");
        long exam = bank(editor, "EXAM");
        create(editor, "/banks/" + exam + "/questions", QUESTION);
        var layout = Map.of("version", 0, "sections", List.of(Map.of("title", "Part",
                "items", List.of(Map.of("kind", "BANK", "id", practice)))), "unsectioned", List.of());
        var saved = call(teacher, HttpMethod.PUT, "/topics/" + topic + "/layout", layout).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long section = json.readTree(saved).path("sections").get(0).path("id").asLong();
        call(teacher, HttpMethod.POST, "/topics/" + topic + "/sections/" + section + "/duplicate", Map.of("version", 1))
                .andExpect(status().isCreated());
        assertEquals(1, jdbc.queryForObject("select count(*) from question_banks where topic_id = ? and mode = 'EXAM'",
                Integer.class, topic));
        call(teacher, HttpMethod.GET, "/topics/" + topic + "/delete-preview", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.banks").value(2)).andExpect(jsonPath("$.counts.questions").value(0));

        long draft = create(teacher, "/levels/" + level + "/topics", Map.of("title", "Draft"));
        create(teacher, "/topics/" + draft + "/lessons", Map.of("type", "VOCABULARY", "title", "Draft lesson"));
        create(teacher, "/topics/" + draft + "/banks", Map.of("title", "Draft bank"));
        call(teacher, HttpMethod.DELETE, "/topics/" + draft, null).andExpect(status().isNoContent());

        long once = create(teacher, "/levels/" + level + "/topics", Map.of("title", "Once published"));
        call(teacher, HttpMethod.POST, "/topics/" + once + "/publish", null).andExpect(status().isOk());
        call(teacher, HttpMethod.POST, "/topics/" + once + "/unpublish", null).andExpect(status().isOk());
        call(teacher, HttpMethod.DELETE, "/topics/" + once, null).andExpect(status().isConflict());
        call(editor, HttpMethod.DELETE, "/topics/" + once, null).andExpect(status().isNoContent());

        long set = json.readTree(call(teacher, HttpMethod.POST, "/topics/" + topic + "/flashcard-sets", Map.of("title", "Cards", "sectionId", section))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("set").path("id").asLong();
        call(teacher, HttpMethod.POST, "/flashcard-sets/" + set + "/cards", Map.of("word", "apple", "meaning", "táo")).andExpect(status().isOk());
        call(teacher, HttpMethod.POST, "/flashcard-sets/" + set + "/publish", null).andExpect(status().isOk());
        call(teacher, HttpMethod.POST, "/flashcard-sets/" + set + "/unpublish", null).andExpect(status().isOk());
        call(teacher, HttpMethod.DELETE, "/flashcard-sets/" + set, null).andExpect(status().isConflict());
        call(editor, HttpMethod.DELETE, "/flashcard-sets/" + set, null).andExpect(status().isNoContent());

        call(teacher, HttpMethod.POST, "/courses", Map.of()).andExpect(status().isForbidden());
        call(teacher, HttpMethod.PATCH, "/courses/" + course, Map.of()).andExpect(status().isForbidden());
        call(teacher, HttpMethod.POST, "/courses/" + course + "/publish", null).andExpect(status().isForbidden());
        call(teacher, HttpMethod.DELETE, "/levels/" + level, null).andExpect(status().isForbidden());
        for (String p : List.of("/course-categories", "/qa", "/placement/banks", "/placement/config")) {
            call(teacher, HttpMethod.GET, p, null).andExpect(status().isForbidden());
        }
    }

    private void notFound(ResultActions response) throws Exception {
        String content = response.andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertFalse(content.contains("Protected") || content.contains("Correct choice") || content.contains("answerKey"));
    }

    private long bank(String token, String mode) throws Exception {
        return create(token, "/topics/" + topic + "/banks", Map.of("title", "Bank", "mode", mode));
    }

    private long create(String token, String path, Object body) throws Exception {
        var result = call(token, HttpMethod.POST, path, body).andExpect(status().isCreated()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("id").asLong();
    }

    private ResultActions call(String token, HttpMethod method, String path, Object body) throws Exception {
        var req = request(method, CMS + path);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        }
        return send(req, token);
    }

    private String actor(String role) throws Exception {
        return staff(role).accessToken();
    }

    private Account staff(String role) throws Exception {
        var account = register(newEmail(), "StrongPass123!");
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", account.id(), role);
        return account;
    }
}
