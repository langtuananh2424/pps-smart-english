package com.pps.smartenglish.placement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** FR-TEST-01, D-265: ca thi nghe theo số lần đặt ở ca, tạm dừng được, không tua. */
@Import(MutableClockConfig.class)
class PlacementListenTest extends PlacementLiveFixtures {

    private long insert(String table, Map<String, Object> cols) {
        return new SimpleJdbcInsert(jdbc).withTableName(table).usingGeneratedKeyColumns("id")
                .usingColumns(cols.keySet().toArray(String[]::new)).executeAndReturnKey(cols).longValue();
    }

    private long audioGroup(Exam e) {
        long audio = insert("media_assets", Map.of("kind", "AUDIO", "status", "READY", "storage_key", "media/audio/" + java.util.UUID.randomUUID(),
                "mime", "audio/mpeg", "size_bytes", 10L, "duration_ms", 60000, "uploaded_by", admin.id()));
        long group = insert("question_groups", Map.of("bank_id", e.bank(), "sort_order", 9, "title", "Section 1", "audio_asset_id", audio));
        jdbc.update("update questions set group_id = ? where id = ?", group, e.listening());
        return group;
    }

    /** Khách của ca chỉ xếp Nghe đầu tiên. */
    private Taker taker(Exam e, Map<String, Object> extra) throws Exception {
        var body = new java.util.HashMap<String, Object>(Map.of("maxUses", 0, "skillOrder", List.of("LISTENING", "READING", "WRITING", "SPEAKING")));
        body.putAll(extra);
        return guest(e.bank(), session(e.bank(), body).token());
    }

    private ResultActions listen(Taker t, long group) throws Exception {
        return as(t, get(url(t, "/listening/" + group)), null);
    }

    private ResultActions play(Taker t, long group) throws Exception {
        return as(t, MockMvcRequestBuilders.post(url(t, "/listening/" + group + "/play")), null);
    }

    private ResultActions progress(Taker t, long group, long ms, boolean ended) throws Exception {
        return as(t, put(url(t, "/listening/" + group + "/progress")), Map.of("positionMs", ms, "ended", ended));
    }

    @Test
    void defaultIsOneListenResumableAndLinkOnlyOnPlay() throws Exception {
        var e = fullBank();
        long group = audioGroup(e);
        var t = taker(e, Map.of());
        assertEquals(1, state(t).at("/live/listenLimit").asInt());
        play(t, group).andExpect(status().isConflict()); // chưa bắt đầu phần Nghe
        var paper = body(start(t, "LISTENING").andExpect(status().isOk()));
        assertEquals(1, paper.get("listenLimit").asInt());
        assertTrue(paper.at("/groups/0/hasAudio").asBoolean());
        assertFalse(paper.toString().contains("fake-storage"), "link audio chỉ đưa khi bấm phát");

        listen(t, group).andExpect(jsonPath("$.remaining").value(1)).andExpect(jsonPath("$.used").value(0)).andExpect(jsonPath("$.active").value(false));
        progress(t, group, 5, false).andExpect(status().isConflict());
        play(t, group).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(0)).andExpect(jsonPath("$.positionMs").value(0))
                .andExpect(jsonPath("$.url").isNotEmpty());
        progress(t, group, 20000, false).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true)).andExpect(jsonPath("$.used").value(1));
        progress(t, group, 1000, false).andExpect(jsonPath("$.positionMs").value(20000)); // không lùi
        play(t, group).andExpect(status().isOk()).andExpect(jsonPath("$.positionMs").value(20000)); // tải lại trang: nghe tiếp
        progress(t, group, 999999, false).andExpect(jsonPath("$.active").value(false)); // quá thời lượng là hết
        play(t, group).andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("play_limit_reached"));
    }

    @Test
    void sessionLimitAppliesPerAttemptAndZeroIsUnlimited() throws Exception {
        var e = fullBank();
        long group = audioGroup(e);
        var two = taker(e, Map.of("listenLimit", 2));
        start(two, "LISTENING").andExpect(status().isOk());
        for (int left = 1; left >= 0; left--) {
            play(two, group).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").value(left));
            progress(two, group, 60000, true).andExpect(jsonPath("$.remaining").value(left));
        }
        play(two, group).andExpect(status().isForbidden());

        var free = taker(e, Map.of("listenLimit", 0));
        start(free, "LISTENING").andExpect(status().isOk());
        for (int i = 0; i < 3; i++) {
            play(free, group).andExpect(status().isOk()).andExpect(jsonPath("$.remaining").isEmpty());
            progress(free, group, 60000, true).andExpect(status().isOk());
        }
    }

    @Test
    void rejectsStrangersOtherGroupsAndClosedStep() throws Exception {
        var e = fullBank();
        long group = audioGroup(e);
        var t = taker(e, Map.of());
        start(t, "LISTENING").andExpect(status().isOk());
        var stranger = new Taker(t.id(), "sai-token", null);
        int hidden = as(stranger, get(url(t, "")), null).andReturn().getResponse().getStatus();
        assertTrue(hidden >= 400);
        play(stranger, group).andExpect(status().is(hidden));
        progress(stranger, group, 1, false).andExpect(status().is(hidden));
        long reading = jdbc.queryForObject("select id from question_groups where bank_id = ? and title = 'Writing'", Long.class, e.bank());
        play(t, reading).andExpect(status().isNotFound());
        play(t, 999999999L).andExpect(status().isNotFound());
        progress(t, group, -1, false).andExpect(status().isBadRequest());
        submit(t, "LISTENING", right(e.listening())).andExpect(status().isOk());
        play(t, group).andExpect(status().isConflict());
    }

    /** Giới hạn chỉ áp cho phần Nghe: audio kèm ở phần Đọc vẫn có link như trước. */
    @Test
    void otherPartsKeepTheirAudio() throws Exception {
        var e = fullBank();
        long group = audioGroup(e);
        jdbc.update("update questions set group_id = null where id = ?", e.listening());
        jdbc.update("update questions set group_id = ? where id = ?", group, e.reading());
        var t = taker(e, Map.of());
        walkTo(t, e, "READING");
        var paper = body(start(t, "READING").andExpect(status().isOk()));
        assertTrue(paper.at("/groups/0/audioUrl").asText().contains("fake-storage"));
        assertTrue(paper.path("listenLimit").isNull() || paper.path("listenLimit").isMissingNode());
        play(t, group).andExpect(status().isConflict());
    }

    /** Lượt bắt đầu trước D-265 vẫn nghe tự do như cũ. */
    @Test
    void attemptsFromBeforeKeepFreeListening() throws Exception {
        var e = fullBank();
        long group = audioGroup(e);
        var t = taker(e, Map.of());
        jdbc.update("update placement_attempts set listen_limit = null where id = ?", t.id());
        var paper = body(start(t, "LISTENING").andExpect(status().isOk()));
        assertTrue(paper.at("/groups/0/audioUrl").asText().contains("fake-storage"));
        play(t, group).andExpect(status().isConflict());
    }

    @Test
    void staffSetsAndChangesListenLimit() throws Exception {
        var e = fullBank();
        var link = session(e.bank(), Map.of("listenLimit", 3));
        asAdmin(get(ADMIN + "/sessions/" + link.id()), null).andExpect(jsonPath("$.listenLimit").value(3));
        var update = sessionBody(e.bank());
        update.remove("testId");
        update.put("listenLimit", 1);
        asAdmin(put(ADMIN + "/sessions/" + link.id()), update).andExpect(status().isOk()).andExpect(jsonPath("$.listenLimit").value(1));
        update.remove("listenLimit"); // không gửi thì giữ
        asAdmin(put(ADMIN + "/sessions/" + link.id()), update).andExpect(status().isOk()).andExpect(jsonPath("$.listenLimit").value(1));
        update.put("listenLimit", 11);
        asAdmin(put(ADMIN + "/sessions/" + link.id()), update).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.listenLimit").exists());
    }
}
