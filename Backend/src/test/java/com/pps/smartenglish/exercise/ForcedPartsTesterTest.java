package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.classroom.repository.ClassReportRepository;
import com.pps.smartenglish.classroom.service.AssignmentReminderService;
import com.pps.smartenglish.classroom.service.ClassService;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.lms.repository.UnitGateRepository;
import com.pps.smartenglish.lms.repository.UnitProgressRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Tester, D-222: completes_bank ở mọi nơi đọc, partIds bất thường, phân quyền theo bản ghi và rò rỉ của Luyện ép nộp từng phần. */
class ForcedPartsTesterTest extends ListeningTestSupport {

    @Autowired UnitGateRepository gates;
    @Autowired UnitProgressRepository progress;
    @Autowired ClassReportRepository reports;
    @Autowired PracticeSetRepository sets;
    @Autowired StudentAttemptRepository attemptRepo;
    @Autowired AssignmentReminderService reminders;

    private record Cls(World w, long id, Account teacher) {
        String base() { return "/api/classes/" + id + "/assignments"; }
    }

    private Cls cls(World w) throws Exception {
        jdbc.update("update courses set delivery_mode = 'CLASS_BASED' where id = ?", w.course());
        var today = LocalDate.now(ClassService.VN);
        long id = insert("classes", Map.of("course_id", w.course(), "name", "Lớp", "starts_on", today.minusDays(1), "ends_on", today.plusDays(60),
                "mode", "ONLINE", "capacity", 20));
        var t = withRole("TEACHER");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", id, t.id(), today.minusDays(2));
        return new Cls(w, id, t);
    }

    private Account member(Cls c) throws Exception {
        var s = student(0);
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', "
                + "TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00')", s.id(), c.w().course());
        jdbc.update("insert into class_members (class_id, course_id, user_id, status, live_key, joined_at) values (?, ?, ?, 'ACTIVE', ?, CURRENT_TIMESTAMP)",
                c.id(), c.w().course(), s.id(), c.w().course() + ":" + s.id());
        return s;
    }

    private long assign(Cls c, int hours, String mode) throws Exception {
        var body = new HashMap<String, Object>(Map.of("bankId", c.w().bank(), "dueAt", Instant.now().plus(hours, ChronoUnit.HOURS).toString()));
        if (mode != null) {
            body.put("mode", mode);
        }
        return idOf(postJson(c.base(), c.teacher(), body).andExpect(status().isCreated()), "id");
    }

    private ResultActions startAssigned(Cls c, long asg, Account s, Long... parts) throws Exception {
        return postJson(c.base() + "/" + asg + "/start", s, Map.of("partIds", List.of(parts)));
    }

    private long startPart(Account u, World w, long part) throws Exception {
        return idOf(postJson("/api/banks/" + w.bank() + "/attempts", u, Map.of("partIds", List.of(part))).andExpect(status().isCreated()), "id");
    }

    private ResultActions submitPart(Account u, World w, long attempt, int from, boolean a, boolean b) throws Exception {
        List<Map<String, Object>> list = new ArrayList<>();
        boolean[] ok = {a, b};
        for (int i = 0; i < 2; i++) {
            list.add(Map.of("questionId", w.q()[from + i], "answer", Map.of("choiceId", ok[i] ? w.right()[from + i] : w.wrong()[from + i])));
        }
        return postJson("/api/attempts/" + attempt + "/submit", u, Map.of("answers", list));
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private World reading() {
        var w = world("LOCKED", null);
        jdbc.update("update question_groups set audio_asset_id = null, transcript_html = null, passage_html = '<p>Bài đọc</p>' where bank_id = ?", w.bank());
        return w;
    }

    // ---------- 1. completes_bank ----------

    @Test
    void unitGateAndProgressCountTheBankOnlyAfterTheLastPart() throws Exception {
        var w = reading();
        var u = student(0);
        long a = startPart(u, w, w.g1());
        submitPart(u, w, a, 0, true, true).andExpect(status().isOk());
        Object[] mid = gates.exerciseCounts(w.topic(), u.id()).get(0);
        assertEquals(1, ((Number) mid[0]).intValue());
        assertEquals(0, ((Number) mid[1]).intValue(), "mới một phần: unit chưa xong");
        assertEquals(1, progress.unfinishedTopicIdsOf(w.course(), List.of(u.id())).size());
        assertTrue(attemptRepo.lastSubmitted(u.id(), List.of(w.bank())).isEmpty(), "lộ trình chưa ghi là đã nộp");

        long b = startPart(u, w, w.g2());
        submitPart(u, w, b, 2, false, false).andExpect(status().isOk());
        assertEquals(1, ((Number) gates.exerciseCounts(w.topic(), u.id()).get(0)[1]).intValue(), "đủ phần là đã nộp dù chưa đạt");
        assertTrue(progress.unfinishedTopicIdsOf(w.course(), List.of(u.id())).isEmpty());
        assertEquals(1, attemptRepo.lastSubmitted(u.id(), List.of(w.bank())).size());
    }

    @Test
    void chapterTestInProgressAndClassReportNeedsEveryPart() throws Exception {
        var w = reading();
        var u = student(0);
        // CMS chỉ cho gắn bộ EXAM; gắn sau khi đã có lượt theo phần để kiểm riêng điều kiện đọc
        submitPart(u, w, startPart(u, w, w.g1()), 0, true, true).andExpect(status().isOk());
        chapterTest(w, w.bank());
        assertEquals(0, reports.chapterTests(w.course(), List.of(u.id())).size());
        assertEquals(0, ((Number) gates.chapterTest(w.topic(), u.id()).get(0)[1]).intValue());
        chapterTest(w, null);
        submitPart(u, w, startPart(u, w, w.g2()), 2, true, true).andExpect(status().isOk());
        submitPart(u, w, startPart(u, w, w.g1()), 0, false, false).andExpect(status().isOk()); // làm lại sau khi đủ: vẫn là đã nộp
        chapterTest(w, w.bank());
        var rows = reports.chapterTests(w.course(), List.of(u.id()));
        assertEquals(1, rows.size());
        assertEquals(null, rows.get(0)[2], "Luyện ép không có điểm (D-142)");
        assertEquals(1, ((Number) gates.chapterTest(w.topic(), u.id()).get(0)[1]).intValue());
        assertTrue(progress.unfinishedTopicIdsOf(w.course(), List.of(u.id())).isEmpty());
    }

    private void chapterTest(World w, Long bank) {
        jdbc.update("update topics set chapter_test_bank_id = ? where id = ?", bank, w.topic());
    }

    @Test
    void reminderStillGoesToAStudentWithOnlySomePartsSubmitted() throws Exception {
        var c = cls(reading());
        var partial = member(c);
        var full = member(c);
        long asg = assign(c, 2, null);
        submitPart(partial, c.w(), idOf(startAssigned(c, asg, partial, c.w().g1()), "id"), 0, true, true).andExpect(status().isOk());
        submitPart(full, c.w(), idOf(startAssigned(c, asg, full, c.w().g1()), "id"), 0, true, true).andExpect(status().isOk());
        submitPart(full, c.w(), idOf(startAssigned(c, asg, full, c.w().g2()), "id"), 2, true, true).andExpect(status().isOk());
        reminders.sendDue();
        assertEquals(1, count("select count(*) from notifications where user_id = ? and type = 'ASSIGNMENT_DUE'", partial.id()));
        assertEquals(0, count("select count(*) from notifications where user_id = ? and type = 'ASSIGNMENT_DUE'", full.id()));
        var mine = body(getJson(c.base() + "/" + asg + "/mine", partial).andExpect(status().isOk()));
        assertEquals("NOT_SUBMITTED", mine.get("status").asText());
        assertFalse(mine.hasNonNull("attemptId"));
        var list = body(getJson(c.base(), c.teacher()).andExpect(status().isOk()));
        assertEquals(1, list.get(0).get("submitted").asInt(), "bộ đếm đã nộp của giáo viên: " + list);
    }

    @Test
    void selfStudyPartsDoNotCompleteAnAssignmentAndViceVersa() throws Exception {
        var c = cls(reading());
        var w = c.w();
        var s = member(c);
        long asg = assign(c, 48, null);
        submitPart(s, w, startPart(s, w, w.g1()), 0, true, true).andExpect(status().isOk());
        submitPart(s, w, idOf(startAssigned(c, asg, s, w.g2()), "id"), 2, true, true).andExpect(status().isOk());
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id = ? and completes_bank", s.id()));
    }

    @Test
    void bestScoreOfTheSetIgnoresPartAttempts() throws Exception {
        var w = reading();
        var u = student(0);
        submitPart(u, w, startPart(u, w, w.g1()), 0, true, true).andExpect(status().isOk());
        assertEquals(null, sets.myStats(u.id(), List.of(w.bank())).get(0)[2], "100% của một phần không phải điểm cao của bộ");
    }

    /** Người soạn thêm câu vào phần đã nộp: web đọc allDone, trạng thái bài giao đọc completes_bank; hai nơi phải cùng kết luận. */
    @Test
    void allDoneAgreesWithCompletesBankWhenAQuestionIsAddedMeanwhile() throws Exception {
        var w = reading();
        var u = student(0);
        submitPart(u, w, startPart(u, w, w.g1()), 0, true, true).andExpect(status().isOk());
        long extra = question(w.bank(), "CHOICE_ONE", 5, "Câu thêm", "{}", "{}");
        jdbc.update("update questions set group_id = ? where id = ?", w.g1(), extra);
        long b = startPart(u, w, w.g2());
        boolean allDone = body(submitPart(u, w, b, 2, true, true).andExpect(status().isOk())).at("/forced/allDone").asBoolean();
        boolean completed = count("select count(*) from student_exercise_attempts where id = ? and completes_bank", b) == 1;
        assertEquals(completed, allDone, "học viên thấy \"đã đủ phần\" trong khi bài vẫn chưa tính là đã nộp");
    }

    @Test
    void concurrentStartsOpenOneAttemptAndDoubleSubmitOfTheLastPartCompletesOnce() throws Exception {
        var w = reading();
        var u = student(0);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var codes = new ArrayList<Integer>();
            List<Callable<Integer>> starts = List.of(w.g1(), w.g2()).stream().<Callable<Integer>>map(p -> () ->
                    postJson("/api/banks/" + w.bank() + "/attempts", u, Map.of("partIds", List.of(p))).andReturn().getResponse().getStatus()).toList();
            for (var f : pool.invokeAll(starts)) {
                codes.add(f.get());
            }
            codes.sort(null);
            assertEquals(List.of(201, 409), codes);
            long open = jdbc.queryForObject("select id from student_exercise_attempts where user_id = ? and submitted_at is null", Long.class, u.id());
            boolean first = jdbc.queryForObject("select min(question_id) from attempt_questions where attempt_id = ?", Long.class, open) == w.q()[0];
            submitPart(u, w, open, first ? 0 : 2, true, true).andExpect(status().isOk());

            long last = startPart(u, w, first ? w.g2() : w.g1());
            Callable<Integer> sub = () -> submitPart(u, w, last, first ? 2 : 0, true, true).andReturn().getResponse().getStatus();
            codes.clear();
            for (var f : pool.invokeAll(List.of(sub, sub))) {
                codes.add(f.get());
            }
            codes.sort(null);
            assertEquals(List.of(200, 409), codes);
            assertEquals(1, count("select count(*) from student_exercise_attempts where user_id = ? and completes_bank", u.id()));
            assertEquals(1, count("select count(*) from xp_events where user_id = ? and source = 'EXERCISE'", u.id()));
        } finally {
            pool.shutdownNow();
        }
    }

    // ---------- 2. partIds ----------

    @Test
    void examOverridesAndUngroupedQuestionsNeverSplit() throws Exception {
        var c = cls(reading());
        var w = c.w();
        var s = member(c);
        long asg = assign(c, 48, "EXAM");
        for (Long[] ids : List.of(new Long[] {w.g1()}, new Long[] {w.g1(), w.g2()})) { // chọn đủ mọi phần cũng không được ở chế độ Thi
            startAssigned(c, asg, s, ids).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("part_retry_not_available"));
        }
        assertFalse(body(getJson(c.base() + "/" + asg + "/forced-parts", s).andExpect(status().isOk())).get("byPart").asBoolean());
        assertEquals(0, count("select count(*) from student_exercise_attempts where user_id = ?", s.id()));

        var loose = reading();
        jdbc.update("update questions set group_id = null where id = ?", loose.q()[3]);
        var u = student(0);
        postJson("/api/banks/" + loose.bank() + "/attempts", u, Map.of("partIds", List.of(loose.g1()))).andExpect(status().isConflict());
        assertFalse(get("/api/banks/" + loose.bank() + "/forced-parts", u, 200).get("byPart").asBoolean());
        for (Object bad : new Object[] {List.of(-1), List.of(0), List.of(1.5), List.of(Map.of()), Map.of("a", 1), List.of(Long.MAX_VALUE)}) {
            postJson("/api/banks/" + loose.bank() + "/attempts", u, Map.of("partIds", bad)).andExpect(status().isBadRequest());
        }
    }

    /** Lượt cũ trước V42 không lưu mode: chế độ hiệu lực theo bộ (AttemptModes.of), kết quả không được mời nộp từng phần. */
    @Test
    void oldExamAttemptWithoutStoredModeIsNotReportedAsByPart() throws Exception {
        var w = reading();
        var u = student(0);
        long id = submitWithId(u, w, true, true, true, true).id();
        jdbc.update("update student_exercise_attempts set mode = null where id = ?", id);
        jdbc.update("update question_banks set mode = 'EXAM' where id = ?", w.bank());
        assertFalse(get("/api/attempts/" + id, u, 200).at("/forced/byPart").asBoolean());
    }

    @Test
    void bankWithVideoIsSubmittedOnceNotByPart() throws Exception {
        var w = reading();
        var u = student(0);
        jdbc.update("update question_groups set video_youtube_id = 'abcdefghijk', video_duration_sec = 60 where id = ?", w.g1());
        assertFalse(get("/api/banks/" + w.bank() + "/forced-parts", u, 200).at("/byPart").asBoolean());
        postJson("/api/banks/" + w.bank() + "/attempts", u, Map.of("partIds", List.of(w.g1()))).andExpect(status().isConflict());
    }

    // ---------- 3. phân quyền ----------

    @Test
    void strangersOtherClassesAndCancelledAssignmentsAreBlocked() throws Exception {
        var c = cls(reading());
        var other = cls(reading());
        var s = member(c);
        var outsider = member(other);
        long asg = assign(c, 48, null);
        String parts = "/" + asg + "/forced-parts";
        getJson(c.base() + parts, outsider).andExpect(status().isNotFound());
        getJson(other.base() + parts, outsider).andExpect(status().isNotFound()); // id bài giao của lớp khác ghép vào lớp mình
        startAssigned(c, asg, outsider, c.w().g1()).andExpect(status().isNotFound());
        startAssigned(other, asg, outsider, c.w().g1()).andExpect(status().isNotFound());
        getJson("/api/classes/" + c.id() + "/assignable/banks/" + c.w().bank() + "/forced-rule", other.teacher()).andExpect(status().is4xxClientError());

        long open = idOf(startAssigned(c, asg, s, c.w().g1()), "id");
        getJson("/api/attempts/" + open + "/forced-hints", outsider).andExpect(status().isNotFound());
        getJson("/api/attempts/" + open + "/forced-hints", c.teacher()).andExpect(status().isNotFound());
        send(MockMvcRequestBuilders.get("/api/banks/" + c.w().bank() + "/forced-parts"), null).andExpect(status().isUnauthorized());

        jdbc.update("update assignments set status = 'CANCELLED' where id = ?", asg);
        submitPart(s, c.w(), open, 0, true, true).andExpect(status().isConflict());
        startAssigned(c, asg, s, c.w().g2()).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("assignment_cancelled"));
    }

    @Test
    void forcedPartsOfALockedPaidBankIsRefused() throws Exception {
        var w = reading();
        jdbc.update("update topics set is_free_trial = false where id = ?", w.topic());
        var u = student(0);
        int read = getJson("/api/banks/" + w.bank(), u).andReturn().getResponse().getStatus();
        assertTrue(read >= 400, "điều kiện đầu: bộ chưa mua không đọc được");
        assertEquals(read, getJson("/api/banks/" + w.bank() + "/forced-parts", u).andReturn().getResponse().getStatus());
    }

    // ---------- 4. rò rỉ ----------

    @Test
    void noResponseOfAForcedBankTellsWhichAnswerWasRight() throws Exception {
        var w = reading();
        for (long q : w.q()) {
            insert("question_hints", Map.of("question_id", q, "sort_order", 1, "content", "GOI-Y-" + q));
        }
        var u = student(0);
        long a = startPart(u, w, w.g1());
        var seen = new ArrayList<String>();
        for (String url : List.of("/api/banks/" + w.bank(), "/api/attempts/" + a, "/api/attempts/" + a + "/progress", "/api/attempts/" + a + "/forced-hints")) {
            seen.add(getJson(url, u).andReturn().getResponse().getContentAsString());
        }
        postJson("/api/attempts/" + a + "/check", u, Map.of("questionId", w.q()[0], "answer", Map.of("choiceId", w.right()[0])))
                .andExpect(status().is4xxClientError());
        seen.add(submitPart(u, w, a, 0, true, false).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        for (String url : List.of("/api/attempts/" + a, "/api/me/attempts", "/api/banks/" + w.bank() + "/forced-parts", "/api/banks/" + w.bank())) {
            seen.add(getJson(url, u).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        }
        for (String s : seen) {
            for (String bad : new String[] {"isCorrect", "correctAnswer", "wrongCount", "hardQuestions", SECRET_EXPLANATION, "GOI-Y-"}) {
                assertFalse(s.contains(bad), bad + " trong " + s);
            }
        }
        getJson("/api/attempts/" + a + "/questions/" + w.q()[1] + "/script", u).andExpect(status().is4xxClientError());
    }

    /** Bài giao đã chốt Luyện ép mà bộ đổi về FREE: lượt vẫn COUNT_ONLY nên gợi ý vẫn không được gắn vào câu. */
    @Test
    void countOnlyAttemptKeepsHintsDetachedAfterTheBankIsUnlocked() throws Exception {
        var c = cls(reading());
        var w = c.w();
        insert("question_hints", Map.of("question_id", w.q()[0], "sort_order", 1, "content", "GOI-Y-CAU-0"));
        var s = member(c);
        long asg = assign(c, 48, null);
        jdbc.update("update question_banks set playback_mode = 'FREE' where id = ?", w.bank());
        startAssigned(c, asg, s, w.g1()).andExpect(status().isOk());
        assertFalse(get("/api/banks/" + w.bank(), s, 200).toString().contains("GOI-Y-CAU-0"));
    }

    // ---------- 5. số lần nghe ----------

    @Test
    void partOwnPlayLimitBeatsTheNumberOfTheAssignment() throws Exception {
        var c = cls(world("LOCKED", null));
        var w = c.w();
        jdbc.update("update question_groups set play_limit = 2 where id = ?", w.g1());
        var s = member(c);
        long asg = idOf(postJson(c.base(), c.teacher(), Map.of("bankId", w.bank(), "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString(),
                "forcedListening", Map.of("playLimit", 1))).andExpect(status().isCreated()), "id");
        long a = idOf(startAssigned(c, asg, s, w.g1()), "id");
        var bank = get("/api/banks/" + w.bank(), s, 200);
        assertEquals(1, bank.get("playLimit").asInt());
        assertEquals(2, bank.at("/groups/0/playLimit").asInt());
        for (int i = 0; i < 2; i++) {
            play(s, a, w.g1()).andExpect(status().isOk());
            playDone(s, a, w.g1()).andExpect(status().isOk());
        }
        play(s, a, w.g1()).andExpect(status().isForbidden());
    }
}
