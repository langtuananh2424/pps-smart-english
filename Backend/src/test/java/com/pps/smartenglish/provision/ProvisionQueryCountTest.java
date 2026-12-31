package com.pps.smartenglish.provision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.SqlCounter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

/** FR-CLS-08, checklist N+1: kiểm lô không tăng số câu SQL theo số tài khoản có sẵn; kết quả từng dòng giữ nguyên. */
@Import(SqlCounter.class)
class ProvisionQueryCountTest extends ProvisionTestBase {

    private long queries(long course, long classId, Account admin, int n) throws Exception {
        var rows = new ArrayList<Map<String, Object>>();
        var expected = new LinkedHashMap<Integer, String>();
        for (int i = 0; i < n; i++) {
            // xen kẽ: chưa có đăng ký (cấp mới), đã có hạn xa (không đổi), nhân sự (lỗi)
            var u = i % 3 == 2 ? withRole("TEACHER") : register(newEmail(), PASSWORD);
            if (i % 3 == 1) {
                jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', "
                        + "TIMESTAMP '2020-01-01 00:00:00', TIMESTAMP '2099-01-01 00:00:00')", u.id(), course);
            }
            rows.add(row(i + 1, u.email(), "Tên", null));
            expected.put(i + 1, i % 3 == 2 ? "ERROR" : "EXISTING");
        }
        var batch = batch(course, classId, "TEMP_PASSWORD", "ALL_OR_NOTHING", rows);
        postJson(BASE + "/check", batch, admin.accessToken()).andExpect(status().isOk());
        SqlCounter.reset();
        var res = postJson(BASE + "/check", batch, admin.accessToken()).andExpect(status().isOk());
        long count = SqlCounter.count();
        for (var r : body(res).get("rows")) {
            assertEquals(expected.get(r.get("row").asInt()), r.get("status").asText(), r.toString());
        }
        return count;
    }

    @Test
    void checkQueryCountDoesNotGrowWithExistingAccounts() throws Exception {
        var admin = withRole("ADMIN");
        long course = course("CLASS_BASED");
        long classId = newClass(course, 100);
        long small = queries(course, classId, admin, 3);
        long big = queries(course, classId, admin, 9);
        System.out.println("[n+1] provision check " + small + " -> " + big);
        assertEquals(small, big);
    }
}
