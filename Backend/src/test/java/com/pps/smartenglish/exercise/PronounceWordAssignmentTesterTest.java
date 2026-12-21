package com.pps.smartenglish.exercise;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.classroom.service.ClassService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Tester D-240 mục (6): điểm Đọc to từ do máy khách tự tính nên dạng này "chỉ dùng ở bộ luyện tập, bộ chế độ thi không nhận". Bài giao
 * có chế độ riêng (D-155) thắng chế độ của bộ: giáo viên giao một bộ PRACTICE ở chế độ EXAM thì lượt của học viên là lượt EXAM và câu
 * Đọc to từ (điểm học viên tự gửi) tính vào điểm bài thi của lớp. PracticeOnlyRule không kiểm đường này (AssignmentService.checkedMode).
 *
 * Tắt chờ chủ dự án quyết: chặn giao chế độ EXAM cho bộ có câu Đọc to từ (test này mô tả hành vi đó), hay chấp nhận rủi ro.
 */
class PronounceWordAssignmentTesterTest extends AiTestSupport {

    private Account withRole(String role) throws Exception {
        var u = register(newEmail(), PASSWORD);
        jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", u.id(), role);
        return login(u.email(), PASSWORD);
    }

    @Test
    @Disabled("D-240: chờ quyết định có chặn bài giao chế độ Thi trên bộ có câu Đọc to từ không (xem báo cáo tester)")
    void examModeAssignmentOfABankHoldingTheTypeIsRejected() throws Exception {
        long course = insert("courses", Map.of("slug", "pwa-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        jdbc.update("update courses set delivery_mode = 'CLASS_BASED' where id = ?", course);
        long lv = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "A", "status", "PUBLISHED"));
        long topic = insert("topics", Map.of("level_id", lv, "title", "Unit", "is_free_trial", true, "status", "PUBLISHED"));
        long bank = insert("question_banks", Map.of("topic_id", topic, "title", "Luyện đọc", "is_trial", false, "status", "PUBLISHED", "mode", "PRACTICE"));
        question(bank, "PRONOUNCE_WORD", 1, "Đọc to từ sau.", "{\"word\":\"cat\",\"phones\":\"K AE T\"}", null);

        LocalDate today = LocalDate.now(ClassService.VN);
        long cls = insert("classes", Map.of("course_id", course, "name", "Lớp", "starts_on", today.minusDays(1), "ends_on", today.plusDays(60),
                "mode", "ONLINE", "capacity", 20));
        var teacher = withRole("TEACHER");
        jdbc.update("insert into class_staff (class_id, user_id, role, assigned_from) values (?, ?, 'TEACHER', ?)", cls, teacher.id(), today.minusDays(2));

        var body = Map.of("bankId", bank, "dueAt", Instant.now().plus(48, ChronoUnit.HOURS).toString(), "mode", "EXAM");
        postJson("/api/classes/" + cls + "/assignments", teacher, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.mode").exists());
        // giao chế độ Luyện tập (hoặc theo bộ) vẫn được
        postJson("/api/classes/" + cls + "/assignments", teacher, Map.of("bankId", bank, "dueAt", Instant.now().plus(72, ChronoUnit.HOURS).toString()))
                .andExpect(status().isCreated());
        send(MockMvcRequestBuilders.get("/api/classes/" + cls + "/assignments"), teacher.accessToken()).andExpect(status().isOk());
    }
}
