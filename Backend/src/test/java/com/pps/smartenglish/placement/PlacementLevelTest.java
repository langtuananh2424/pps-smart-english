package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.placement.api.PlacementBandReader;
import com.pps.smartenglish.support.ApiTestBase;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class PlacementLevelTest extends ApiTestBase {
    private static final String PASSWORD = "Password123!";
    private static final String CMS = "/api/admin/cms";
    private static final String BANKS = CMS + "/placement/banks";
    private static final String COURSES = CMS + "/placement/level-courses";
    private static final String ATTEMPTS = "/api/placement/attempts";

    @Autowired PlacementBandReader bandReader;
    private Account admin;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("delete from placement_level_courses");
        jdbc.update("update courses set band_from = null, band_to = null");
        jdbc.update("update placement_config set max_retakes = null");
        jdbc.update("update question_banks set status = 'DRAFT' where purpose = 'PLACEMENT'");
        var u = student();
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'ADMIN'", u.id());
        admin = login(u.email(), PASSWORD);
    }

    @AfterEach
    void clearCourseMappings() {
        jdbc.update("delete from placement_level_courses");
    }

    @Test
    void rulesCrudIsPerBankSortedAndAudited() throws Exception {
        long bank = bank("CEFR");
        long other = bank("CEFR");
        String url = rulesUrl(bank);
        call(get(url), admin, null).andExpect(status().isOk()).andExpect(content().json("[]"));
        var rules = List.of(rule("READING", 90, "B2"), rule("GRAMMAR", 20, "A1"), rule("READING", 0, "PRE_A1"));
        var saved = body(call(put(url), admin, Map.of("rules", rules)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].skill").value("GRAMMAR"))
                .andExpect(jsonPath("$[1].minPercent").value(0)).andExpect(jsonPath("$[2].level").value("B2")));
        assertEquals(saved, body(call(get(url), admin, null).andExpect(status().isOk())));
        call(get(rulesUrl(other)), admin, null).andExpect(content().json("[]"));
        replaceRules(bank, List.of(rule("LISTENING", 10, "A2"))).andExpect(jsonPath("$.length()").value(1));
        replaceRules(bank, List.of()).andExpect(content().json("[]"));
        call(get(url), admin, null).andExpect(content().json("[]"));
        assertEquals(3, count("select count(*) from audit_logs where target_type = 'PLACEMENT_LEVEL_RULES' and target_id = ?", String.valueOf(bank)));

        for (long invalid : List.of(bank("IELTS"), Long.MAX_VALUE)) {
            call(get(rulesUrl(invalid)), admin, null).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
            replaceRules(invalid, List.of()).andExpect(status().isNotFound()).andExpect(jsonPath("$.error.code").value("bank_not_found"));
        }
    }

    @Test
    void rejectsInvalidRulesAndUnauthorizedRequests() throws Exception {
        long bank = bank("CEFR");
        var u = student();
        call(get(rulesUrl(bank)), u, null).andExpect(status().isForbidden());
        call(put(rulesUrl(bank)), u, Map.of("rules", List.of())).andExpect(status().isForbidden());
        var invalids = List.of(
                List.of(rule("SPEAKING", 20, "A1")),
                List.of(rule("READING", -1, "A1")),
                List.of(rule("READING", 101, "A1")),
                List.of(rule("READING", 10.5, "A1")),
                List.of(rule("READING", 20, "B3")),
                List.of(rule("READING", 20, "A1"), rule("READING", 20, "A2")),
                List.of(rule("READING", 90, "A1"), rule("READING", 20, "B1")),
                Collections.nCopies(61, rule("READING", 20, "A1")));
        for (var invalid : invalids) {
            replaceRules(bank, invalid).andExpect(status().isBadRequest());
        }
        call(put(rulesUrl(bank)), admin, Map.of()).andExpect(status().isBadRequest());
        replaceRules(bank, List.of(Map.of("skill", "READING", "minPercent", 20))).andExpect(status().isBadRequest());
        replaceRules(bank, List.of(Map.of("level", "A1", "minPercent", 20))).andExpect(status().isBadRequest());
        replaceRules(bank, List.of(Map.of("skill", "READING", "level", "A1"))).andExpect(status().isBadRequest());
        replaceRules(bank, Collections.singletonList(null)).andExpect(status().isBadRequest());
        call(get(rulesUrl(bank)), admin, null).andExpect(content().json("[]"));
    }

    @Test
    void coursesCrudReturnsAllLevelsRejectsBadInputAndSupportsNullOrOmission() throws Exception {
        long published = course("PUBLISHED", "Khóa B1");
        long another = course("PUBLISHED", "Khóa A2");
        long draft = course("DRAFT", "Nháp");
        var empty = body(call(get(COURSES), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(7)));
        assertEquals(List.of("PRE_A1", "A1", "A2", "B1", "B2", "C1", "C2"),
                java.util.stream.StreamSupport.stream(empty.spliterator(), false).map(r -> r.get("level").asText()).toList());
        call(get(COURSES), admin, null).andExpect(jsonPath("$[0].courseId").value((Object) null))
                .andExpect(jsonPath("$[0].courseTitle").value((Object) null));
        var assigned = body(replaceCourses(List.of(mapping("B1", published), mapping("A2", another))).andExpect(status().isOk())
                .andExpect(jsonPath("$[3].courseId").value(published)).andExpect(jsonPath("$[3].courseTitle").value("Khóa B1")));
        assertEquals(assigned, body(call(get(COURSES), admin, null)));
        replaceCourses(List.of(mapping("B1", another), mapping("A2", null))).andExpect(status().isOk())
                .andExpect(jsonPath("$[3].courseId").value(another)).andExpect(jsonPath("$[2].courseId").value((Object) null));
        replaceCourses(List.of(mapping("C2", another))).andExpect(status().isOk())
                .andExpect(jsonPath("$[3].courseId").value((Object) null)).andExpect(jsonPath("$[6].courseId").value(another));
        var u = student();
        call(get(COURSES), u, null).andExpect(status().isForbidden());
        call(put(COURSES), u, Map.of("courses", List.of())).andExpect(status().isForbidden());
        for (var invalid : List.of(List.of(mapping("B3", published)), List.of(mapping("A1", draft)),
                List.of(mapping("A1", Long.MAX_VALUE)), List.of(mapping("A1", null), mapping("A1", published)),
                Collections.nCopies(8, mapping("A1", published)))) {
            replaceCourses(invalid).andExpect(status().isBadRequest());
        }
        call(put(COURSES), admin, Map.of()).andExpect(status().isBadRequest());
        replaceCourses(List.of(Map.of("level", "A1", "courseId", 2.5))).andExpect(status().isBadRequest());
        replaceCourses(List.of(Map.of("courseId", published))).andExpect(status().isBadRequest());
        replaceCourses(Collections.singletonList(null)).andExpect(status().isBadRequest());
        call(get(COURSES), admin, null).andExpect(jsonPath("$[6].courseId").value(another));
        replaceCourses(List.of()).andExpect(status().isOk()).andExpect(jsonPath("$[6].courseId").value((Object) null));
        assertEquals(0, count("select count(*) from placement_level_courses"));
    }

    @Test
    void concurrentReplacementsAreSerializedEvenWhenEmpty() throws Exception {
        long bank = bank("CEFR");
        long course = course("PUBLISHED", "Khóa A1");
        parallel(() -> replaceRules(bank, List.of(rule("READING", 20, "A1"))),
                () -> replaceRules(bank, List.of(rule("READING", 20, "B1"))));
        call(get(rulesUrl(bank)), admin, null).andExpect(jsonPath("$.length()").value(1));
        parallel(() -> replaceCourses(List.of(mapping("A1", course))),
                () -> replaceCourses(List.of(mapping("B1", course))));
        assertEquals(1, count("select count(*) from placement_level_courses"));
    }

    @Test
    void submitPersistsLevelAndRecommendationDoesNotOverwriteIeltsBand() throws Exception {
        long ielts = bank("IELTS", "READING");
        call(put(CMS + "/placement/band-rules"), admin, Map.of("rules", List.of(Map.of("skill", "READING", "minPercent", 0, "band", 6))))
                .andExpect(status().isOk());
        publish(ielts).andExpect(status().isOk());
        long ieltsCourse = course("PUBLISHED", "IELTS");
        jdbc.update("update courses set band_from = 5, band_to = 7 where id = ?", ieltsCourse);
        var u = student();
        var old = start(ielts, u);
        submit(old, u, Set.of("READING")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.overallBand").value(6)).andExpect(jsonPath("$.result.overallLevel").value((Object) null))
                .andExpect(jsonPath("$.result.skills.READING.level").value((Object) null))
                .andExpect(jsonPath("$.result.recommendedCourse.courseId").value(ieltsCourse));
        jdbc.update("update placement_attempts set skill_results = jsonb_set(skill_results::jsonb, '{READING}', (skill_results::jsonb->'READING') - 'level')::json where id = ?",
                old.get("attemptId").asLong());

        long bank = bank("CEFR", "READING", "GRAMMAR");
        replaceRules(bank, List.of(rule("READING", 100, "B1"), rule("GRAMMAR", 0, "A2"))).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());
        long course = course("PUBLISHED", "Khóa B1");
        replaceCourses(List.of(mapping("B1", course))).andExpect(status().isOk());
        var started = start(bank, u);
        submit(started, u, Set.of("READING")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.overallBand").value((Object) null))
                .andExpect(jsonPath("$.result.overallLevel").value("B1"))
                .andExpect(jsonPath("$.result.skills.READING.band").value((Object) null))
                .andExpect(jsonPath("$.result.skills.READING.level").value("B1"))
                .andExpect(jsonPath("$.result.skills.GRAMMAR.level").value("A2"))
                .andExpect(jsonPath("$.result.recommendedCourse.courseId").value(course));
        replaceRules(bank, List.of(rule("READING", 0, "C2"), rule("GRAMMAR", 0, "C2"))).andExpect(status().isOk());
        send(get("/api/me/placement"), u.accessToken()).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.overallLevel").value("B1"))
                .andExpect(jsonPath("$.result.skills.READING.level").value("B1"))
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[1].overallBand").value(6))
                .andExpect(jsonPath("$.results[1].skills.READING.level").value((Object) null));
        jdbc.update("update courses set status = 'DRAFT' where id = ?", course);
        send(get("/api/me/placement"), u.accessToken()).andExpect(jsonPath("$.result.recommendedCourse").value((Object) null));
        send(get("/api/me/recommendation"), u.accessToken()).andExpect(jsonPath("$.band").value(6))
                .andExpect(jsonPath("$.course.courseId").value(ieltsCourse));
        assertEquals(0, new BigDecimal("6").compareTo(bandReader.latestBand(u.id()).orElseThrow().overall()));
    }

    @Test
    void guestResultKeepsLevelStoredAtSubmitAndHasNoCourse() throws Exception {
        long bank = bank("CEFR", "READING");
        replaceRules(bank, List.of(rule("READING", 50, "B2"))).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());
        long course = course("PUBLISHED", "Khóa B2");
        replaceCourses(List.of(mapping("B2", course))).andExpect(status().isOk());
        var guest = start(bank, null);
        submit(guest, null, Set.of("READING")).andExpect(status().isOk()).andExpect(jsonPath("$.result.overallLevel").value("B2"))
                .andExpect(jsonPath("$.result.recommendedCourse").value((Object) null));
        replaceRules(bank, List.of()).andExpect(status().isOk());
        call(MockMvcRequestBuilders.get(ATTEMPTS + "/" + guest.get("attemptId").asLong()).header("X-Placement-Token", guest.get("guestToken").asText()), null, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.overallLevel").value("B2"))
                .andExpect(jsonPath("$.result.skills.READING.level").value("B2"))
                .andExpect(jsonPath("$.result.recommendedCourse").value((Object) null));
    }

    @Test
    void publishAllowsNoTableButRejectsPartialTableAndMissingLevelsStayNull() throws Exception {
        long bank = bank("CEFR", "READING", "GRAMMAR");
        replaceRules(bank, List.of(rule("READING", 100, "B1"))).andExpect(status().isOk());
        publish(bank).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("placement_level_rules_missing"))
                .andExpect(jsonPath("$.error.detailCodes.levelRules").value("placement_level_rules_missing"));
        replaceRules(bank, List.of()).andExpect(status().isOk());
        publish(bank).andExpect(status().isOk());
        var u = student();
        submit(start(bank, u), u, Set.of("READING")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.overallLevel").value((Object) null))
                .andExpect(jsonPath("$.result.skills.READING.level").value((Object) null));
        replaceRules(bank, List.of(rule("READING", 100, "B1"))).andExpect(status().isOk());
        var another = student();
        submit(start(bank, another), another, Set.of("READING")).andExpect(status().isOk())
                .andExpect(jsonPath("$.result.skills.READING.level").value("B1"))
                .andExpect(jsonPath("$.result.skills.GRAMMAR.level").value((Object) null))
                .andExpect(jsonPath("$.result.overallLevel").value((Object) null))
                .andExpect(jsonPath("$.result.recommendedCourse").value((Object) null));
    }

    private Account student() throws Exception {
        return register(newEmail(), PASSWORD);
    }

    private ResultActions call(MockHttpServletRequestBuilder req, Account account, Object payload) throws Exception {
        if (payload != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload));
        }
        return account == null ? mvc.perform(req) : send(req, account.accessToken());
    }

    private JsonNode body(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private long bank(String kind, String... skills) throws Exception {
        long bank = body(call(MockMvcRequestBuilders.post(BANKS), admin, Map.of("title", "Đề " + kind, "kind", kind, "timeLimitSec", 600))
                .andExpect(status().isCreated())).get("id").asLong();
        for (String skill : skills) {
            call(MockMvcRequestBuilders.post(CMS + "/banks/" + bank + "/questions"), admin, Map.of("type", "CHOICE_ONE", "prompt", "Câu " + skill,
                    "skill", skill, "choices", List.of(Map.of("label", "A", "content", "Sai", "isCorrect", false),
                            Map.of("label", "B", "content", "Đúng", "isCorrect", true)))).andExpect(status().isCreated());
        }
        return bank;
    }

    private ResultActions publish(long bank) throws Exception {
        return call(MockMvcRequestBuilders.post(BANKS + "/" + bank + "/publish"), admin, null);
    }

    private long course(String status, String title) {
        return new SimpleJdbcInsert(jdbc).withTableName("courses").usingGeneratedKeyColumns("id")
                .usingColumns("slug", "title", "status").executeAndReturnKey(Map.of("slug", "cefr-" + UUID.randomUUID(),
                        "title", title, "status", status)).longValue();
    }

    private static String rulesUrl(long bank) { return BANKS + "/" + bank + "/level-rules"; }

    private ResultActions replaceRules(long bank, List<?> rules) throws Exception {
        return call(put(rulesUrl(bank)), admin, Map.of("rules", rules));
    }

    private ResultActions replaceCourses(List<?> courses) throws Exception {
        return call(put(COURSES), admin, Map.of("courses", courses));
    }

    private static Map<String, Object> rule(String skill, Number percent, String level) {
        return Map.of("skill", skill, "minPercent", percent, "level", level);
    }

    private static Map<String, Object> mapping(String level, Long courseId) {
        var map = new java.util.HashMap<String, Object>();
        map.put("level", level);
        map.put("courseId", courseId);
        return map;
    }

    private JsonNode start(long bank, Account u) throws Exception {
        return body(call(MockMvcRequestBuilders.post(ATTEMPTS).header("X-Real-IP", newIp()), u, PlacementStartBody.of(bank)).andExpect(status().isCreated()));
    }

    private ResultActions submit(JsonNode started, Account u, Set<String> correct) throws Exception {
        var answers = new ArrayList<Map<String, Object>>();
        for (JsonNode question : started.get("questions")) {
            String wanted = correct.contains(question.get("skill").asText()) ? "B" : "A";
            for (JsonNode choice : question.get("choices")) {
                if (wanted.equals(choice.get("label").asText())) {
                    answers.add(Map.of("questionId", question.get("id").asLong(), "answer", Map.of("choiceId", choice.get("id").asLong())));
                }
            }
        }
        var req = MockMvcRequestBuilders.post(ATTEMPTS + "/" + started.get("attemptId").asLong() + "/submit");
        if (u == null) {
            req.header("X-Placement-Token", started.get("guestToken").asText());
        }
        return call(req, u, Map.of("answers", answers));
    }

    private void parallel(Callable<ResultActions> first, Callable<ResultActions> second) throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var task : pool.invokeAll(List.of(first, second))) {
                task.get().andExpect(status().isOk());
            }
        }
    }
}
