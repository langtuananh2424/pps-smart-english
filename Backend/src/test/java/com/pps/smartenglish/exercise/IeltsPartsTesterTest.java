package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester D-182: Phần (Part) dùng chung lượt nghe, số lần nghe riêng, kết quả Nghe ép và script theo Phần; nhóm con không lộ dữ liệu. */
class IeltsPartsTesterTest extends ListeningTestSupport {

    /** Bộ hai nhóm của ListeningTestSupport, nhưng g2 thành nhóm con của g1 (không audio, không script riêng). */
    private World partWorld(String mode, Integer bankLimit) {
        var w = world(mode, bankLimit);
        jdbc.update("update question_groups set part_id = ?, audio_asset_id = null, transcript_html = null where id = ?", w.g1(), w.g2());
        return w;
    }

    @Test
    void childGroupPlaysShareTheParentPartCount() throws Exception {
        var w = partWorld("EXAM", 2);
        var u = student(0);
        long a = startAttempt(u, w);
        play(u, a, w.g2()).andExpect(status().isOk()).andExpect(jsonPath("$.playNo").value(1));
        play(u, a, w.g1()).andExpect(status().isOk()).andExpect(jsonPath("$.playNo").value(2)).andExpect(jsonPath("$.remaining").value(0));
        play(u, a, w.g2()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("play_limit_reached"));
        assertEquals(2, count("select count(*) from audio_plays where attempt_id = ? and group_id = ?", a, w.g1()));
        assertEquals(0, count("select count(*) from audio_plays where attempt_id = ? and group_id = ?", a, w.g2()));
    }

    @Test
    void partPlayLimitOverridesBankLimitAndFreeStaysUncounted() throws Exception {
        var w = partWorld("EXAM", 1);
        jdbc.update("update question_groups set play_limit = 3 where id = ?", w.g1());
        var u = student(0);
        long a = startAttempt(u, w);
        play(u, a, w.g2()).andExpect(status().isOk()).andExpect(jsonPath("$.playLimit").value(3)).andExpect(jsonPath("$.remaining").value(2));

        var free = partWorld("FREE", null);
        jdbc.update("update question_groups set play_limit = 1 where id = ?", free.g1());
        long f = startAttempt(u, free);
        for (int i = 0; i < 3; i++) {
            play(u, f, free.g1()).andExpect(status().isOk()).andExpect(jsonPath("$.playbackMode").value("FREE"));
        }
        assertEquals(0, count("select count(*) from audio_plays where attempt_id = ?", f));
    }

    @Test
    void lockedPartLimitAppliesToCompleteToo() throws Exception {
        var w = partWorld("LOCKED", null); // luật mặc định 3 lần
        jdbc.update("update question_groups set play_limit = 1 where id = ?", w.g1());
        var u = student(0);
        long a = startAttempt(u, w);
        play(u, a, w.g2()).andExpect(status().isOk()).andExpect(jsonPath("$.playLimit").value(1));
        playDone(u, a, w.g2()).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(0));
        play(u, a, w.g1()).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("play_limit_reached"));
    }

    @Test
    void forcedResultAggregatesChildQuestionsUnderTheirPart() throws Exception {
        var w = partWorld("LOCKED", null);
        var u = student(0);
        var forced = submit(u, w, true, false, true, true).get("forced");
        assertEquals(1, forced.get("parts").size(), forced.toString());
        assertEquals(w.g1(), forced.at("/parts/0/groupId").asLong());
        assertEquals("Part 1", forced.at("/parts/0/title").asText());
        assertEquals(3, forced.at("/parts/0/correct").asInt());
        assertEquals(4, forced.at("/parts/0/total").asInt());
    }

    @Test
    void partThresholdCountsChildQuestionsAndChildThresholdIsRejected() throws Exception {
        var w = partWorld("LOCKED", null);
        var admin = withRole("ADMIN");
        String url = "/api/admin/cms/banks/" + w.bank() + "/forced-listening";
        put(url, admin, Map.of("groupThresholds", List.of(Map.of("groupId", w.g2(), "passPct", 50)))).andExpect(status().isBadRequest());
        assertEquals(0, count("select count(*) from forced_listening_rules where bank_id = ?", w.bank()));
        put(url, admin, Map.of("groupThresholds", List.of(Map.of("groupId", w.g1(), "passPct", 75)))).andExpect(status().isOk());
        var u = student(0);
        assertFalse(submit(u, w, true, true, false, false).at("/forced/passed").asBoolean(), "2/4 (sai ở nhóm con) không đạt");
        org.junit.jupiter.api.Assertions.assertTrue(submit(u, w, true, true, true, false).at("/forced/passed").asBoolean(), "3/4 = 75% phải đạt");
        org.junit.jupiter.api.Assertions.assertTrue(submit(u, w, true, true, false, false).at("/forced/passed").asBoolean(), "đã đạt thì lượt sau thấp hơn không mất (D-210)");
    }

    @Test
    void scriptOfChildQuestionComesFromParentPart() throws Exception {
        var w = partWorld("LOCKED", null);
        var admin = withRole("ADMIN");
        put("/api/admin/cms/banks/" + w.bank() + "/forced-listening", admin, Map.of("hintEveryN", 1, "wrongThreshold", 1))
                .andExpect(status().isOk());
        var u = student(0);
        var s = submitWithId(u, w, true, true, false, true); // q2 (nhóm con) sai
        getJson("/api/attempts/" + s.id() + "/scripts/" + w.q()[2], u).andExpect(status().isOk())
                .andExpect(jsonPath("$.html").value("<p>SCRIPT-PART-1</p>"));
    }

    @Test
    void learnerGroupViewCarriesPartLinkButNoScriptOrAnswers() throws Exception {
        var w = partWorld("EXAM", 2);
        jdbc.update("update question_groups set play_limit = 2 where id = ?", w.g1());
        var u = student(0);
        String raw = getJson("/api/banks/" + w.bank(), u).andExpect(status().isOk())
                .andExpect(jsonPath("$.groups[1].partId").value(w.g1())).andExpect(jsonPath("$.groups[1].hasAudio").value(false))
                .andExpect(jsonPath("$.groups[0].playLimit").value(2)).andReturn().getResponse().getContentAsString();
        for (String leak : List.of("SCRIPT-PART", "transcript", "isCorrect", "is_correct", SECRET_EXPLANATION, "media/audio")) {
            assertFalse(raw.contains(leak), "lộ " + leak);
        }
    }

    /** Tách nhóm con có câu cần audio khỏi Phần thì câu mất audio: phải bị chặn như khi gỡ audio của nhóm. */
    @Test
    void detachingChildWithAudioQuestionsIsRejected() throws Exception {
        var w = partWorld("EXAM", 2);
        long q = question(w.bank(), "GAP_FILL", 9, "Nghe chép", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\",\"maxWords\":6}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"It is a nice day.\"]}}}");
        jdbc.update("update questions set variant = 'DICTATION' where id = ?", q);
        jdbc.update("update questions set group_id = ? where id = ?", w.g2(), q);
        var admin = withRole("ADMIN");
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + w.g2()).contentType(MediaType.APPLICATION_JSON).content("{\"partId\":null}"),
                admin.accessToken()).andExpect(status().isBadRequest());
        assertEquals(w.g1(), jdbc.queryForObject("select part_id from question_groups where id = ?", Long.class, w.g2()));
    }

    /** Gỡ audio của Phần khi nhóm con còn câu cần audio phải bị chặn. */
    @Test
    void removingPartAudioWhileChildNeedsItIsRejected() throws Exception {
        var w = partWorld("EXAM", 2);
        long q = question(w.bank(), "GAP_FILL", 9, "Nghe chép", "{\"gaps\":[{\"id\":\"1\",\"mode\":\"TYPE\",\"maxWords\":6}]}",
                "{\"gaps\":{\"1\":{\"accepted\":[\"It is a nice day.\"]}}}");
        jdbc.update("update questions set variant = 'DICTATION' where id = ?", q);
        jdbc.update("update questions set group_id = ? where id = ?", w.g2(), q);
        var admin = withRole("ADMIN");
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + w.g1()).contentType(MediaType.APPLICATION_JSON).content("{\"audioAssetId\":null}"),
                admin.accessToken()).andExpect(status().isBadRequest());
    }

    @Test
    void hugePlayLimitIsRejectedNotTruncated() throws Exception {
        var w = world("EXAM", 2);
        var admin = withRole("ADMIN");
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + w.g1()).contentType(MediaType.APPLICATION_JSON).content("{\"playLimit\":4294967297}"),
                admin.accessToken()).andExpect(status().isBadRequest());
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + w.g1()).contentType(MediaType.APPLICATION_JSON).content("{\"playLimit\":-1}"),
                admin.accessToken()).andExpect(status().isBadRequest());
        send(MockMvcRequestBuilders.patch("/api/admin/cms/groups/" + w.g1()).contentType(MediaType.APPLICATION_JSON).content("{\"partId\":\"abc\"}"),
                admin.accessToken()).andExpect(status().isBadRequest());
    }
}
