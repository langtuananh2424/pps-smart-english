package com.pps.smartenglish.retention;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.retention.service.LeaderboardService;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * HV-GAME-08: bảng xếp hạng XP tuần. Kiểm theo lớp vì CSDL test dùng chung giữa các test (bảng toàn hệ thống có cả học viên
 * của test khác); phần toàn hệ thống dùng XP rất lớn để chắc chắn đứng đầu.
 */
class LeaderboardTest extends AiTestSupport {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final AtomicLong REF = new AtomicLong(System.nanoTime());

    private Account named(String name) throws Exception {
        var u = student(0);
        jdbc.update("update user_profiles set display_name = ? where user_id = ?", name, u.id());
        return u;
    }

    /** XP ghi thẳng vào sổ cái với thời điểm cho trước (tham chiếu ngẫu nhiên để không đụng unique). */
    private void xp(Account u, int amount, Instant at) {
        jdbc.update("insert into xp_events (user_id, source, ref_id, xp, created_at) values (?, 'LESSON', ?, ?, ?)",
                u.id(), REF.incrementAndGet(), amount, Timestamp.from(at));
        jdbc.update("update user_profiles set xp = xp + ? where user_id = ?", amount, u.id());
    }

    private long newClass() {
        long c = insert("courses", Map.of("slug", "lb-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        LocalDate d = LocalDate.now(VN);
        return insert("classes", Map.of("course_id", c, "name", "Lớp " + UUID.randomUUID().toString().substring(0, 4),
                "starts_on", d.minusDays(10), "ends_on", d.plusDays(60), "mode", "ONLINE", "capacity", 20));
    }

    private void join(long classId, Account u, String status) {
        long course = jdbc.queryForObject("select course_id from classes where id = ?", Long.class, classId);
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                classId, course, u.id(), status, "ACTIVE".equals(status) ? classId + ":" + u.id() : null);
    }

    private JsonNode board(Account u, String query) throws Exception {
        return json.readTree(getJson("/api/me/leaderboard" + query, u).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString());
    }

    private List<String> names(JsonNode board) {
        List<String> out = new ArrayList<>();
        board.get("entries").forEach(e -> out.add(e.get("name").asText()));
        return out;
    }

    private void hide(Account u, boolean hidden) throws Exception {
        send(MockMvcRequestBuilders.put("/api/me/leaderboard/visibility").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("hidden", hidden))), u.accessToken()).andExpect(status().isNoContent());
    }

    @Test
    void classBoardRanksThisWeekXpOfActiveStudentsOnly() throws Exception {
        Instant now = Instant.now();
        long cls = newClass();
        var an = named("An");
        var binh = named("Bình");
        var chi = named("Chi");
        var dung = named("Dũng");
        var locked = named("Khóa");
        var left = named("Rời lớp");
        var teacher = named("Cô giáo");
        var idle = named("Chưa học");
        for (var u : List.of(an, binh, chi, dung, locked, idle)) {
            join(cls, u, "ACTIVE");
        }
        join(cls, left, "WITHDRAWN");
        join(cls, teacher, "ACTIVE");
        jdbc.update("delete from user_roles where user_id = ?", teacher.id());
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = 'TEACHER'", teacher.id());

        xp(an, 30, now);
        xp(an, 20, now);
        xp(binh, 40, now);
        xp(chi, 40, now);
        xp(dung, 10, now);
        xp(dung, 500, now.minus(Duration.ofDays(8))); // tuần trước không tính
        xp(locked, 900, now);
        xp(left, 900, now);
        xp(teacher, 900, now);
        jdbc.update("update users set status = 'LOCKED' where id = ?", locked.id());

        JsonNode b = board(binh, "?scope=CLASS&classId=" + cls);
        assertEquals("CLASS", b.get("scope").asText());
        assertEquals(List.of("An", "Bình", "Chi", "Dũng"), names(b));
        List<Integer> ranks = new ArrayList<>();
        b.get("entries").forEach(e -> ranks.add(e.get("rank").asInt()));
        assertEquals(List.of(1, 2, 2, 4), ranks); // cùng XP cùng hạng
        assertEquals(50, b.at("/entries/0/weekXp").asLong());
        assertEquals(10, b.at("/entries/3/weekXp").asLong());
        assertTrue(b.at("/entries/1/me").asBoolean());
        assertFalse(b.at("/entries/0/me").asBoolean());
        assertEquals("Tập sự", b.at("/entries/0/title").asText());
        assertEquals(2, b.at("/me/rank").asInt());
        assertEquals(40, b.at("/me/weekXp").asLong());

        LocalDate monday = LocalDate.parse(b.get("weekStart").asText());
        assertEquals(java.time.DayOfWeek.MONDAY, monday.getDayOfWeek());
        assertEquals(monday.plusDays(6).toString(), b.get("weekEnd").asText());
        assertTrue(b.get("classes").toString().contains("\"id\":" + cls));

        JsonNode mine = board(idle, "?scope=CLASS&classId=" + cls);
        assertTrue(mine.at("/me/rank").isNull()); // tuần này chưa có XP
        assertEquals(0, mine.at("/me/weekXp").asLong());
    }

    @Test
    void hiddenNameIsMaskedForOthersButNotForSelf() throws Exception {
        Instant now = Instant.now();
        long cls = newClass();
        var an = named("An");
        var binh = named("Bình");
        join(cls, an, "ACTIVE");
        join(cls, binh, "ACTIVE");
        xp(an, 30, now);
        xp(binh, 20, now);

        hide(an, true);
        JsonNode other = board(binh, "?scope=CLASS&classId=" + cls);
        assertEquals(List.of(LeaderboardService.ANONYMOUS, "Bình"), names(other));
        assertTrue(other.at("/entries/0/title").isNull());
        assertEquals(30, other.at("/entries/0/weekXp").asLong()); // vẫn được xếp hạng

        JsonNode self = board(an, "?scope=CLASS&classId=" + cls);
        assertEquals("An", self.at("/entries/0/name").asText());
        assertTrue(self.at("/me/hidden").asBoolean());

        hide(an, false);
        assertEquals(List.of("An", "Bình"), names(board(binh, "?scope=CLASS&classId=" + cls)));
    }

    @Test
    void globalBoardPutsTopWeeklyXpFirst() throws Exception {
        Instant now = Instant.now();
        var top = named("Quán quân " + UUID.randomUUID().toString().substring(0, 6));
        xp(top, 1_500_000_000, now);

        JsonNode b = board(top, "");
        assertEquals("ALL", b.get("scope").asText());
        assertTrue(b.get("classId").isNull());
        assertEquals(1, b.at("/me/rank").asInt());
        assertTrue(b.at("/entries/0/me").asBoolean());
        assertTrue(b.get("entries").size() <= 50);
        assertEquals("Chuyên gia", b.at("/entries/0/title").asText());
        // dọn để không đè các test khác cũng kiểm hạng toàn hệ thống
        jdbc.update("update users set status = 'LOCKED' where id = ?", top.id());
    }

    @Test
    void classOfSomeoneElseIsNotFoundAndBadScopeIsRejected() throws Exception {
        long cls = newClass();
        var member = named("Thành viên");
        var outsider = named("Người ngoài");
        join(cls, member, "ACTIVE");

        getJson("/api/me/leaderboard?scope=CLASS&classId=" + cls, outsider).andExpect(status().isNotFound());
        getJson("/api/me/leaderboard?scope=CLASS", member).andExpect(status().isBadRequest());
        getJson("/api/me/leaderboard?scope=SCHOOL", member).andExpect(status().isBadRequest());
        send(MockMvcRequestBuilders.put("/api/me/leaderboard/visibility").contentType(MediaType.APPLICATION_JSON).content("{}"),
                member.accessToken()).andExpect(status().isBadRequest());
    }
}
