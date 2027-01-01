package com.pps.smartenglish.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.lms.service.UnitUnlockService;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-LMS-07: bộ thẻ từ (soạn, học, điều kiện mở unit, bố cục phần học). */
class FlashcardTest extends AiTestSupport {

    private static final String CMS = "/api/admin/cms";

    @Autowired UnitUnlockService unlock;

    private Account admin;
    private long course;
    private long level;
    private long topic;
    private long next;
    private long section;

    @BeforeEach
    void setUp() throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
        course = insert("courses", Map.of("slug", "fc-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED",
                "target_type", "IELTS", "sequential", true));
        level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = topic(0);
        next = topic(1);
        section = insert("topic_sections", Map.of("topic_id", topic, "title", "Từ vựng", "sort_order", 0));
    }

    private long topic(int order) {
        return insert("topics", Map.of("level_id", level, "title", "Unit " + order, "is_free_trial", false,
                "status", "PUBLISHED", "sort_order", order));
    }

    private Account learner() throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', ?, null)",
                s.id(), course, OffsetDateTime.parse("2020-01-01T00:00:00Z"));
        return s;
    }

    private JsonNode call(String method, String url, Account who, Object body, int expected) throws Exception {
        var req = MockMvcRequestBuilders.request(org.springframework.http.HttpMethod.valueOf(method), url);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        var response = send(req, who.accessToken()).andReturn().getResponse();
        assertEquals(expected, response.getStatus(), url + " " + response.getContentAsString());
        String text = response.getContentAsString();
        return text.isEmpty() ? null : json.readTree(text);
    }

    private long createSet() throws Exception {
        return call("POST", CMS + "/topics/" + topic + "/flashcard-sets", admin, Map.of("title", "Bộ 1", "sectionId", section), 201)
                .get("set").get("id").asLong();
    }

    private long addCard(long set, String word, String meaning) throws Exception {
        var body = new HashMap<String, Object>();
        body.put("word", word);
        body.put("meaning", meaning);
        var cards = call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, body, 200).get("cards");
        return cards.get(cards.size() - 1).get("id").asLong();
    }

    private void publish(long set, int expected) throws Exception {
        call("POST", CMS + "/flashcard-sets/" + set + "/publish", admin, null, expected);
    }

    private JsonNode flip(Account who, long set, long card, int expected) throws Exception {
        return call("PUT", "/api/me/flashcard-sets/" + set + "/cards/" + card, who, Map.of("flipped", true), expected);
    }

    private static List<String> words(JsonNode cards) {
        var out = new ArrayList<String>();
        cards.forEach(c -> out.add(c.get("word").asText()));
        return out;
    }

    private boolean locked(Account who) {
        return unlock.lockedTopicIds(who.id(), course, true).contains(next);
    }

    @Test
    void publishingIsBlockedForEmptySetOrCardWithoutMeaningAndPublishedStaysValid() throws Exception {
        long set = createSet();
        publish(set, 400);
        long ok = addCard(set, "apple", "quả táo");
        long bad = addCard(set, "pear", null);
        var error = call("POST", CMS + "/flashcard-sets/" + set + "/publish", admin, null, 400).get("error");
        assertTrue(error.get("message").asText().contains("pear"), error.toString());
        assertEquals(bad, error.get("details").get("cardIds").get(0).asLong());
        call("DELETE", CMS + "/flashcard-sets/" + set + "/cards/" + bad, admin, null, 200);
        publish(set, 200);
        call("PUT", CMS + "/flashcard-sets/" + set + "/cards/" + ok, admin, Map.of("word", "apple"), 400);
        call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, Map.of("word", "plum"), 400);
        call("DELETE", CMS + "/flashcard-sets/" + set + "/cards/" + ok, admin, null, 400);
        call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, Map.of("word", "x", "meaning", "y", "audioAssetId", 999999), 400);
    }

    @Test
    void cardsCanBeReorderedAndAreLimited() throws Exception {
        long set = createSet();
        long a = addCard(set, "a", "1");
        long b = addCard(set, "b", "2");
        var view = call("PUT", CMS + "/flashcard-sets/" + set + "/order", admin, Map.of("cardIds", List.of(b, a)), 200);
        assertEquals(List.of("b", "a"), words(view.get("cards")));
        call("PUT", CMS + "/flashcard-sets/" + set + "/order", admin, Map.of("cardIds", List.of(a)), 409);
        jdbc.update("insert into flashcards (set_id, word) select ?, 'w' || g from generate_series(1, 98) g", set);
        call("POST", CMS + "/flashcard-sets/" + set + "/cards", admin, Map.of("word", "one too many"), 400);
    }

    @Test
    void completingAllFlipsOpensNextUnitAndBothQueriesAgree() throws Exception {
        long set = createSet();
        long a = addCard(set, "a", "1");
        long b = addCard(set, "b", "2");
        var s = learner();
        assertFalse(locked(learner()), "bộ nháp không tính"); // người khác: unit đã mở thì giữ mở (D-259)
        flip(s, set, a, 404);
        publish(set, 200);
        String gate = "/api/me/courses/" + course + "/units/" + next + "/gate";

        assertTrue(locked(s));
        assertEquals(1, call("GET", gate, s, null, 200).get("flashcards").get("total").asInt());
        assertTrue(flip(s, set, a, 200).get("completedAt").isNull());
        assertTrue(flip(s, set, a, 200).get("completedAt").isNull(), "ghi lặp không sai");
        call("PUT", "/api/me/flashcard-sets/" + set + "/cards/" + a, s, Map.of("remembered", true), 200);
        var progress = flip(s, set, b, 200);
        assertFalse(progress.get("completedAt").isNull(), "lật hết là xong, không cần nhớ hết");
        assertEquals(1, progress.get("rememberedCardIds").size());
        assertFalse(locked(s));
        assertFalse(call("GET", gate, s, null, 200).get("locked").asBoolean());

        awaitUnitOpenings();
        addCard(set, "c", "3");
        assertFalse(locked(s), "thêm thẻ sau khi hoàn thành vẫn giữ");
        var view = call("GET", "/api/me/flashcard-sets/" + set, s, null, 200);
        assertEquals(3, view.get("cards").size());
        assertEquals(course, view.get("courseId").asLong());
        assertFalse(view.get("progress").get("completedAt").isNull());

        var roadmap = call("GET", "/api/me/courses/" + course + "/roadmap", s, null, 200).get("levels").get(0).get("topics").get(0);
        assertEquals("FLASHCARD", roadmap.get("sections").get(0).get("items").get(0).get("kind").asText());
        assertTrue(roadmap.get("flashcards").get(0).get("completed").asBoolean());
        assertEquals(3, roadmap.get("flashcards").get(0).get("cardCount").asInt());
    }

    @Test
    void deletingTheLastUnflippedCardCompletesTheSet() throws Exception {
        long set = createSet();
        long a = addCard(set, "a", "1");
        long b = addCard(set, "b", "2");
        publish(set, 200);
        var s = learner();
        flip(s, set, a, 200);
        call("DELETE", CMS + "/flashcard-sets/" + set + "/cards/" + b, admin, null, 200);
        assertFalse(locked(s));
    }

    @Test
    void accessFollowsEnrollmentFreeTrialAndUnitLock() throws Exception {
        long set = createSet();
        long a = addCard(set, "a", "1");
        publish(set, 200);
        var stranger = student(0);
        call("GET", "/api/me/flashcard-sets/" + set, stranger, null, 403);
        flip(stranger, set, a, 403);
        jdbc.update("update topics set is_free_trial = true where id = ?", topic);
        flip(stranger, set, a, 200);

        // bộ thứ hai nằm ở unit sau: còn khóa thì từ chối
        jdbc.update("update topics set is_free_trial = false where id = ?", topic);
        long later = insert("flashcard_sets", Map.of("topic_id", next, "title", "Sau", "status", "PUBLISHED"));
        long card = insert("flashcards", Map.of("set_id", later, "word", "z", "meaning", "z"));
        var s = learner();
        assertEquals("unit_locked", call("GET", "/api/me/flashcard-sets/" + later, s, null, 403).get("error").get("code").asText());
        flip(s, later, card, 403);
        flip(s, set, card, 404);
    }

    @Test
    void layoutNeedsFlashcardItemsAndDuplicateCopiesThemAsDraft() throws Exception {
        long set = createSet();
        addCard(set, "a", "1");
        publish(set, 200);
        jdbc.update("update flashcard_sets set practice_enabled = true where id = ?", set);
        int version = count("select layout_version from topics where id = ?", topic);
        var part = new HashMap<String, Object>(Map.of("id", section, "title", "Từ vựng", "items", List.of()));
        // client cũ không biết thẻ từ: 409, không mất gì
        call("PUT", CMS + "/topics/" + topic + "/layout", admin,
                Map.of("version", version, "sections", List.of(part), "unsectioned", List.of()), 409);
        part.put("items", List.of(Map.of("kind", "FLASHCARD", "id", set)));
        call("PUT", CMS + "/topics/" + topic + "/layout", admin,
                Map.of("version", version, "sections", List.of(part), "unsectioned", List.of()), 200);

        var copy = call("POST", CMS + "/topics/" + topic + "/sections/" + section + "/duplicate", admin,
                Map.of("version", version + 1), 201);
        long copied = copy.get("sections").get(1).get("items").get(0).get("id").asLong();
        var view = call("GET", CMS + "/flashcard-sets/" + copied, admin, null, 200);
        assertEquals("DRAFT", view.get("set").get("status").asText());
        assertTrue(view.get("set").get("practiceEnabled").asBoolean(), "bản sao giữ công tắc luyện từ");
        assertEquals(List.of("a"), words(view.get("cards")));

        var tree = call("GET", CMS + "/courses/" + course, admin, null, 200);
        assertEquals(2, tree.get("levels").get(0).get("topics").get(0).get("flashcardSets").size());
    }

    @Test
    void practiceIsSwitchedOnPerSetAfterPreview() throws Exception {
        long set = createSet();
        String practice = CMS + "/flashcard-sets/" + set + "/practice";
        String[] words = {"apple", "river", "chair", "window", "garden", "yellow", "doctor", "winter"};
        for (int i = 0; i < words.length; i++) {
            addCard(set, words[i], i < 3 ? "nghĩa " + i : null);
        }
        assertEquals("vocab_practice_too_few", call("PUT", practice, admin, Map.of("enabled", true), 409).at("/error/code").asText(),
                "thẻ chưa có nghĩa không tính");
        assertEquals(0, call("GET", practice + "-preview", admin, null, 200).size());
        jdbc.update("update flashcards set meaning = 'nghĩa của ' || word, example = 'I see ' || word || ' here.' where set_id = ?", set);
        jdbc.update("update flashcards set example = 'Many rivers.' where set_id = ? and word = 'river'", set);

        var view = call("PUT", practice, admin, Map.of("enabled", true), 200);
        assertTrue(view.at("/set/practiceEnabled").asBoolean());
        assertEquals(7, view.at("/practice/examples").asInt());
        assertEquals(List.of(view.get("cards").get(1).get("id").asLong()), json.convertValue(view.at("/practice/badExampleCardIds"),
                new com.fasterxml.jackson.core.type.TypeReference<List<Long>>() {}));
        assertEquals(1, count("select count(*) from audit_logs where target_type = 'FLASHCARD_SET' and target_id = ? and action = 'UPDATE'"
                + " and after_value::text like '%practiceEnabled\": true%'", String.valueOf(set)));
        var preview = call("GET", practice + "-preview", admin, null, 200);
        assertTrue(preview.size() > 0);
        preview.forEach(q -> assertTrue(q.at("/result/correct").asBoolean(), "xem trước hiện sẵn đáp án"));
        assertEquals(0, count("select count(*) from vocab_practice_sessions where set_id = ?", set));

        call("DELETE", CMS + "/flashcard-sets/" + set + "/cards/" + view.get("cards").get(0).get("id").asLong(), admin, null, 200);
        call("PUT", practice, admin, Map.of(), 400);
        assertFalse(call("PUT", practice, admin, Map.of("enabled", false), 200).at("/set/practiceEnabled").asBoolean());
        call("PUT", practice, learner(), Map.of("enabled", true), 403);
        call("GET", practice + "-preview", learner(), null, 403);
    }

    @Test
    void deletingSetsAndTopicsRespectsLearnerProgress() throws Exception {
        long set = createSet();
        long a = addCard(set, "a", "1");
        publish(set, 200);
        var preview = call("GET", CMS + "/topics/" + topic + "/delete-preview", admin, null, 200);
        assertEquals(1, preview.get("counts").get("flashcardSets").asInt());
        var s = learner();
        flip(s, set, a, 200);
        send(delete(CMS + "/flashcard-sets/" + set), admin.accessToken())
                .andExpect(r -> assertEquals(409, r.getResponse().getStatus()));
        send(delete(CMS + "/topics/" + topic), admin.accessToken())
                .andExpect(r -> assertEquals(409, r.getResponse().getStatus()));
        jdbc.update("delete from flashcard_set_progress where set_id = ?", set);
        send(delete(CMS + "/topics/" + topic), admin.accessToken())
                .andExpect(r -> assertEquals(204, r.getResponse().getStatus()));
        assertEquals(0, count("select count(*) from flashcards where set_id = ?", set));
        send(get(CMS + "/flashcard-sets/" + set), admin.accessToken())
                .andExpect(r -> assertEquals(404, r.getResponse().getStatus()));
    }

    @Test
    void glossaryCopySkipsWordsAlreadyInTheSetAndCopiesValues() throws Exception {
        long set = createSet();
        addCard(set, "Apple", "táo");
        long lesson = insert("lessons", Map.of("topic_id", topic, "type", "VOCABULARY", "title", "Bài", "status", "PUBLISHED",
                "video_source", "YOUTUBE", "video_ref", "abc", "duration_sec", 60));
        long apple = glossary(lesson, "apple");
        long pear = glossary(lesson, "pear");
        var body = Map.of("lessonId", lesson, "glossaryIds", List.of(apple, pear));
        var view = call("POST", CMS + "/flashcard-sets/" + set + "/glossary", admin, body, 200);
        assertEquals(List.of("Apple", "pear"), words(view.get("cards")));
        jdbc.update("update lesson_glossary set meaning_vi = 'đổi' where id = ?", pear);
        view = call("POST", CMS + "/flashcard-sets/" + set + "/glossary", admin, body, 200);
        assertEquals(2, view.get("cards").size());
        assertEquals("nghĩa pear", view.get("cards").get(1).get("meaning").asText());
        call("POST", CMS + "/flashcard-sets/" + set + "/glossary", admin, Map.of("lessonId", lesson, "glossaryIds", List.of(999999)), 400);
    }

    private long glossary(long lesson, String word) {
        return insert("lesson_glossary", Map.of("lesson_id", lesson, "phrase", word, "phrase_key", word,
                "meaning_vi", "nghĩa " + word, "source", "MANUAL"));
    }
}
