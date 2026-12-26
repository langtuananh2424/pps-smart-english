package com.pps.smartenglish.placement;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.context.annotation.Import;

/** FR-ADM-06, D-262 đợt 2: link, ca, chấm Viết, kết quả và soạn đề phía nhân viên. */
@Import(MutableClockConfig.class)
class AdminPlacementLiveTest extends PlacementLiveFixtures {

    private static final String RESULTS = ADMIN + "/results";

    @Test
    void eachStaffApiChecksItsPermission() throws Exception {
        var bank = writingBank();
        var link = link(bank.bank(), null);
        long session = soonSession(3);
        var t = submittedWriting(bank);
        var teacher = withRole("TEACHER");
        var support = withRole("SUPPORT");
        var student = register(newEmail(), PASSWORD);
        for (String url : new String[] {"/links", "/links/" + link.id(), "/links/" + link.id() + "/attempts", "/sessions",
                "/grading", "/grading/" + t.id(), "/results/links"}) {
            mvc.perform(get(ADMIN + url)).andExpect(status().isUnauthorized());
            send(get(ADMIN + url), student.accessToken()).andExpect(status().isForbidden());
            send(get(ADMIN + url), admin.accessToken()).andExpect(status().isOk());
        }
        send(get(ADMIN + "/links"), teacher.accessToken()).andExpect(status().isForbidden());
        send(get(ADMIN + "/links"), support.accessToken()).andExpect(status().isForbidden());
        send(MockMvcRequestBuilders.post(ADMIN + "/links/" + link.id() + "/revoke"), teacher.accessToken()).andExpect(status().isForbidden());
        send(get(ADMIN + "/sessions"), teacher.accessToken()).andExpect(status().isOk());
        send(get(ADMIN + "/sessions"), support.accessToken()).andExpect(status().isOk());
        send(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + session + "/cancel"), teacher.accessToken()).andExpect(status().isForbidden());
        send(delete(ADMIN + "/sessions/" + session + "/attempts/" + t.id()), support.accessToken()).andExpect(status().isForbidden());
        send(get(ADMIN + "/grading"), teacher.accessToken()).andExpect(status().isOk());
        send(get(ADMIN + "/grading"), support.accessToken()).andExpect(status().isForbidden());
        send(MockMvcRequestBuilders.post(ADMIN + "/grading/" + t.id() + "/claim"), support.accessToken()).andExpect(status().isForbidden());
        send(get(RESULTS + "/links"), teacher.accessToken()).andExpect(status().isOk());
        send(get(RESULTS + "/links"), support.accessToken()).andExpect(status().isOk());
    }

    @Test
    void resultsNameTheLinkAndFilterByIt() throws Exception {
        jdbc.update("delete from placement_attempts");
        var bank = writingBank();
        long noted = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), Map.of("testId", bank.bank(), "note", "Lớp 9A")).andExpect(status().isCreated()))
                .get("id").asLong();
        String token = jdbc.queryForObject("select token_hash from placement_links where id = ?", String.class, noted);
        var url = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), Map.of("testId", bank.bank())).andExpect(status().isCreated()));
        long bare = url.get("id").asLong();
        link(bank.bank(), null); // chưa ai dùng: không có trong bộ lọc
        var fromNoted = link(bank.bank(), 0);
        var viaBare = guest(bank.bank(), url.get("url").asText().split("link=")[1]);
        var viaFresh = guest(bank.bank(), fromNoted.token());
        var plain = guest(bank.bank(), null);
        asAdmin(get(RESULTS + "?linkId=" + bare), null).andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(viaBare.id())).andExpect(jsonPath("$.data[0].link.id").value(bare))
                .andExpect(jsonPath("$.data[0].link.note").value(nullValue()));
        asAdmin(get(RESULTS + "?linkId=" + noted), null).andExpect(jsonPath("$.data.length()").value(0));
        asAdmin(get(RESULTS + "?linkId=x"), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.linkId").exists());
        asAdmin(get(RESULTS + "/" + plain.id()), null).andExpect(jsonPath("$.link").value(nullValue()));
        asAdmin(get(RESULTS + "/" + viaBare.id()), null).andExpect(jsonPath("$.link.id").value(bare));
        asAdmin(get(RESULTS + "?page=1"), null).andExpect(jsonPath("$.data[?(@.id==" + plain.id() + " && @.link == null)]").isNotEmpty());
        asAdmin(get(RESULTS + "/links"), null).andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$[0].id").value(fromNoted.id())).andExpect(jsonPath("$[0].testTitle").value("Đề đầu vào"))
                .andExpect(jsonPath("$[?(@.id==" + noted + ")]").isEmpty()).andExpect(content().string(not(containsString(token))))
                .andExpect(content().string(not(containsString(fromNoted.token()))));
        assertFalse(viaFresh.id() == viaBare.id());
    }

    @Test
    void onlyTheHolderGradesAndTwoTeachersCannotBothClaim() throws Exception {
        var bank = writingBank();
        var t = submittedWriting(bank);
        var first = withRole("TEACHER");
        var second = withRole("TEACHER");
        String url = ADMIN + "/grading/" + t.id();
        var codes = parallel(List.of(() -> code(send(MockMvcRequestBuilders.post(url + "/claim"), first.accessToken())),
                () -> code(send(MockMvcRequestBuilders.post(url + "/claim"), second.accessToken()))));
        assertEquals(List.of(200, 409), codes.stream().sorted().toList());
        var holder = codes.get(0) == 200 ? first : second;
        var other = holder == first ? second : first;
        gradeAs(other, url, 6.0).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_grade_not_holder"));
        gradeAs(holder, url, 6.3).andExpect(status().isBadRequest());
        gradeAs(holder, url, 9.5).andExpect(status().isBadRequest());
        send(get(url), holder.accessToken()).andExpect(status().isOk()).andExpect(jsonPath("$.canGrade").value(true))
                .andExpect(jsonPath("$.mine").value(true)).andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.writing.questions[0].text").value("Một bài viết ngắn"))
                .andExpect(jsonPath("$.writing.questions[0].wordCount").value(4)).andExpect(jsonPath("$.writing.groups.length()").value(1))
                .andExpect(jsonPath("$.writing.groups[0].passageHtml").value(containsString(SECRET_PASSAGE)))
                .andExpect(jsonPath("$.writing.questions[0].groupId").isNumber()).andExpect(jsonPath("$.skills.READING.band").value(7.0));
        send(get(url), other.accessToken()).andExpect(jsonPath("$.canGrade").value(false)).andExpect(jsonPath("$.canRelease").value(false))
                .andExpect(jsonPath("$.holder.name").value("Học viên"));
        send(get(ADMIN + "/grading").param("status", "CLAIMED"), other.accessToken())
                .andExpect(jsonPath("$.data[?(@.attemptId==" + t.id() + ")].phoneMasked").value("091***5678"))
                .andExpect(content().string(not(containsString("0912345678"))));
        send(MockMvcRequestBuilders.post(url + "/release"), other.accessToken()).andExpect(status().isForbidden());
        asAdmin(MockMvcRequestBuilders.post(url + "/release"), null).andExpect(status().isOk());
        send(MockMvcRequestBuilders.post(url + "/claim"), other.accessToken()).andExpect(status().isOk());
        gradeAs(other, url, 6.5).andExpect(status().isOk()).andExpect(jsonPath("$.band").value(6.5));
        send(get(ADMIN + "/grading").param("status", "GRADED"), other.accessToken())
                .andExpect(jsonPath("$.data[?(@.attemptId==" + t.id() + ")].band").value(6.5));
        send(get(ADMIN + "/grading").param("status", "X"), other.accessToken()).andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.ResultActions gradeAs(Account a, String url, double band) throws Exception {
        return send(put(url + "/writing").contentType("application/json")
                .content(json.writeValueAsString(Map.of("band", band))), a.accessToken());
    }

    @Test
    void sessionRulesAndSeatRemoval() throws Exception {
        var bank = speakingBank();
        Instant now = Instant.now();
        for (var bad : List.of(Map.of("startsAt", now.plusSeconds(600).toString(), "entryUntil", now.plusSeconds(600).toString()),
                Map.of("startsAt", now.minusSeconds(600).toString(), "entryUntil", now.minusSeconds(60).toString()))) {
            asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.entryUntil").exists());
        }
        var times = Map.<String, Object>of("startsAt", now.plusSeconds(300).toString(), "entryUntil", now.plusSeconds(900).toString());
        for (int capacity : new int[] {0, 501}) {
            var req = new java.util.HashMap<>(times);
            req.put("capacity", capacity);
            asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), req).andExpect(status().isBadRequest());
        }
        long session = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions"), times).andExpect(status().isCreated())
                .andExpect(jsonPath("$.capacity").value(10))).get("id").asLong();
        var link = link(bank.bank(), 0);
        var a = guest(bank.bank(), link.token());
        var b = guest(bank.bank(), link.token());
        for (var t : List.of(a, b)) {
            submitAuto(t, bank);
            write(t, bank, "bài");
            choose(t, session).andExpect(status().isOk());
        }
        var one = new java.util.HashMap<>(times);
        one.put("capacity", 1);
        asAdmin(put(ADMIN + "/sessions/" + session), one).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("placement_session_capacity"));
        asAdmin(get(RESULTS + "?status=BOOKED&sessionId=" + session), null).andExpect(jsonPath("$.data.length()").value(2));
        asAdmin(delete(ADMIN + "/sessions/" + session + "/attempts/" + b.id()), null).andExpect(status().isNoContent());
        asAdmin(delete(ADMIN + "/sessions/" + session + "/attempts/" + b.id()), null).andExpect(status().isNotFound());
        assertEquals("CHOOSE_SESSION", stage(b));
        asAdmin(put(ADMIN + "/sessions/" + session), one).andExpect(status().isOk()).andExpect(jsonPath("$.booked").value(1));
        choose(b, session).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("placement_session_full"));
        clock.set(now.plusSeconds(301));
        asAdmin(get(RESULTS + "?status=SPEAKING&sessionId=" + session), null).andExpect(jsonPath("$.data[0].id").value(a.id()));
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/grading/" + a.id() + "/speaking/claim"), null).andExpect(status().isOk());
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/grading/" + a.id() + "/speaking/invite"), null).andExpect(status().isOk());
        asAdmin(delete(ADMIN + "/sessions/" + session + "/attempts/" + a.id()), null).andExpect(status().isConflict());
        clock.reset();
        asAdmin(MockMvcRequestBuilders.post(ADMIN + "/sessions/" + session + "/cancel"), null).andExpect(jsonPath("$.status").value("CANCELLED"));
        asAdmin(put(ADMIN + "/sessions/" + session), times).andExpect(status().isConflict());
        asAdmin(get(ADMIN + "/sessions?scope=PAST"), null).andExpect(jsonPath("$.data[?(@.id==" + session + ")]").isEmpty());
        asAdmin(get(ADMIN + "/sessions?scope=x"), null).andExpect(status().isBadRequest());
    }

    @Test
    void linksListWhoUsedThemAndResultsShowStatusAndCode() throws Exception {
        var bank = writingBank();
        var created = body(asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), Map.of("testId", bank.bank(), "note", "Nhóm thử 7B"))
                .andExpect(status().isCreated()));
        long id = created.get("id").asLong();
        String token = created.get("url").asText().split("\\?link=")[1];
        asAdmin(get(ADMIN + "/links/" + id), null).andExpect(jsonPath("$.maxUses").value(1)).andExpect(jsonPath("$.usedCount").value(0))
                .andExpect(content().string(not(containsString(token))));
        assertEquals(1, count("select count(*) from placement_links where id = ? and expires_at > now() + interval '29 days'"
                + " and expires_at < now() + interval '31 days'", id));
        assertEquals(0, count("select count(*) from audit_logs where after_value::text like ?", "%" + token + "%"));
        for (var bad : List.of(Map.of("testId", bank.bank(), "maxUses", 1001), Map.of("testId", bank.bank(), "maxUses", -1),
                Map.of("testId", 999999999L), Map.of("testId", bank.bank(), "expiresAt", "2000-01-01T00:00:00Z"))) {
            asAdmin(MockMvcRequestBuilders.post(ADMIN + "/links"), bad).andExpect(status().isBadRequest());
        }
        var t = guest(bank.bank(), token);
        submitAuto(t, bank);
        asAdmin(get(ADMIN + "/links?q=thử 7b"), null).andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].usedCount").value(1));
        asAdmin(get(ADMIN + "/links/" + id + "/attempts"), null).andExpect(jsonPath("$.data[0].id").value(t.id()))
                .andExpect(jsonPath("$.data[0].status").value("NEED_WRITING")).andExpect(jsonPath("$.data[0].phoneMasked").value("091***5678"));
        String code = state(t).at("/live/code").asText();
        asAdmin(get(RESULTS + "/" + t.id()), null).andExpect(jsonPath("$.examCode").value(code))
                .andExpect(jsonPath("$.pendingSkills[0]").value("WRITING")).andExpect(jsonPath("$.status").value("NEED_WRITING"));
        var seen = body(send(get(RESULTS + "/" + t.id()), withRole("TEACHER").accessToken()).andExpect(status().isOk()));
        assertFalse(seen.has("examCode"));
        send(get(RESULTS + "/" + t.id()), withRole("SUPPORT").accessToken()).andExpect(jsonPath("$.examCode").value(code));
        var graded = submittedWriting(bank);
        asAdmin(get(RESULTS + "?status=GRADING"), null).andExpect(jsonPath("$.data[?(@.id==" + graded.id() + ")]").isNotEmpty());
    }

    @Test
    void staffListsTakePageAndLimit() throws Exception {
        var bank = writingBank();
        soonSession(3);
        soonSession(3);
        var link = link(bank.bank(), 0);
        for (int i = 0; i < 2; i++) {
            guest(bank.bank(), link.token());
            submittedWriting(bank);
        }
        for (String url : new String[] {"/links", "/links/" + link.id() + "/attempts", "/sessions", "/grading"}) {
            asAdmin(get(ADMIN + url + "?limit=1"), null).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
            asAdmin(get(ADMIN + url + "?limit=1&page=2"), null).andExpect(jsonPath("$.data.length()").value(1))
                    .andExpect(jsonPath("$.total").isNumber());
            asAdmin(get(ADMIN + url + "?limit=0"), null).andExpect(status().isBadRequest());
            asAdmin(get(ADMIN + url + "?page=0"), null).andExpect(status().isBadRequest());
        }
    }

    @Test
    void cmsRulesForWritingQuestions() throws Exception {
        var bank = writingBank();
        String questions = CMS + "/banks/" + bank.bank() + "/questions";
        var payload = Map.of("task", "t", "requiredWords", 10);
        assertEquals("WRITING", jdbc.queryForObject("select skill from questions where id = ?", String.class, bank.writing()));
        asAdmin(MockMvcRequestBuilders.post(questions), Map.of("type", "WRITING", "prompt", "p", "payload", payload, "skill", "READING"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.skill").exists());
        asAdmin(MockMvcRequestBuilders.post(questions), Map.of("type", "CHOICE_ONE", "prompt", "p", "skill", "WRITING",
                "choices", List.of(Map.of("label", "A", "content", "a", "isCorrect", true), Map.of("label", "B", "content", "b"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.skill").exists());
        asAdmin(MockMvcRequestBuilders.post(questions), Map.of("type", "SPEAKING", "prompt", "p", "skill", "READING")).andExpect(status().isBadRequest());
        asAdmin(patch(CMS + "/questions/" + bank.writing()), Map.of("prompt", "Đề mới")).andExpect(status().isOk())
                .andExpect(jsonPath("$.skill").value("WRITING"));

        asAdmin(patch(CMS + "/banks/" + bank.bank()), Map.of("writingTimeLimitSec", 120)).andExpect(status().isOk())
                .andExpect(jsonPath("$.writingTimeLimitSec").value(120));
        var t = guest(bank.bank(), link(bank.bank(), null).token());
        asAdmin(patch(CMS + "/banks/" + bank.bank()), Map.of("writingTimeLimitSec", 999)).andExpect(status().isOk());
        assertEquals(120, state(t).at("/live/writingTimeLimitSec").asInt()); // chụp lúc bắt đầu

        long cefr = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"), Map.of("title", "CEFR", "timeLimitSec", 600, "kind", "CEFR"))).get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + cefr + "/questions"), Map.of("type", "WRITING", "prompt", "p", "payload", payload))
                .andExpect(status().isBadRequest());
        asAdmin(patch(CMS + "/banks/" + cefr), Map.of("writingTimeLimitSec", 120)).andExpect(status().isBadRequest());

        long only = body(asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks"), Map.of("title", "Chỉ Viết", "timeLimitSec", 600))).get("id").asLong();
        asAdmin(MockMvcRequestBuilders.post(CMS + "/banks/" + only + "/questions"), Map.of("type", "WRITING", "prompt", "p", "payload", payload))
                .andExpect(status().isCreated());
        asAdmin(MockMvcRequestBuilders.post(CMS + "/placement/banks/" + only + "/publish"), null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.questions").exists());
    }
}
