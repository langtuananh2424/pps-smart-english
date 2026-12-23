package com.pps.smartenglish.provision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** FR-CLS-08 (D-206): nhập danh sách, cấp khóa, xếp lớp, giao thông tin đăng nhập. */
class StudentProvisionApiTest extends ProvisionTestBase {

    @Test
    void onlyProvisionPermissionCanUseApi() throws Exception {
        var student = register(newEmail(), PASSWORD);
        var teacher = withRole("TEACHER");
        long c = course("SELF_PACED");
        var body = batch(c, null, "INVITE", null, List.of(row(2, newEmail(), "An", null)));
        postJson(BASE + "/check", body, student.accessToken()).andExpect(status().isForbidden());
        postJson(BASE + "/check", body, teacher.accessToken()).andExpect(status().isForbidden());
        send(get(BASE + "/courses"), withRole("TRAINING_MANAGER").accessToken()).andExpect(status().isOk());
    }

    @Test
    void checkReportsEveryRowWithoutWriting() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var staff = withRole("TEACHER");
        String fresh = newEmail();
        long c = course("SELF_PACED");
        int users = count("select count(*) from users");
        var rows = List.of(row(2, fresh, "Nguyễn Văn An", "05/09/2012"), row(3, fresh.toUpperCase(), "Trùng", null),
                row(4, "khong-phai-email", "B", null), row(5, newEmail(), null, null), row(6, newEmail(), "C", "31/02/2012"),
                row(7, staff.email(), "D", null));
        var res = body(postJson(BASE + "/check", batch(c, null, "INVITE", null, rows), mgr.accessToken()).andExpect(status().isOk()));
        assertThat(res.get("written").asBoolean()).isFalse();
        assertThat(res.at("/rows/0/status").asText()).isEqualTo("NEW");
        assertThat(res.at("/rows/1/errorCode").asText()).isEqualTo("row_username_duplicate");
        assertThat(res.at("/rows/1/error").asText()).isEqualTo("Same username as row 2");
        assertThat(res.at("/rows/2/errorCode").asText()).isEqualTo("email_format_invalid");
        assertThat(res.at("/rows/3/errorCode").asText()).isEqualTo("row_full_name_missing");
        assertThat(res.at("/rows/4/errorCode").asText()).isEqualTo("date_of_birth_format");
        assertThat(res.at("/rows/5/errorCode").asText()).isEqualTo("row_staff_account");
        assertThat(res.at("/summary/errors").asInt()).isEqualTo(5);
        assertThat(count("select count(*) from users")).isEqualTo(users);
    }

    @Test
    void inviteCreatesPendingAccountGrantsAccessPlacesAndAudits() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long c = course("CLASS_BASED");
        long cls = newClass(c, 10);
        String email = newEmail();
        var b = batch(c, cls, "INVITE", null, List.of(row(2, email.toUpperCase(), "Trần Thị Bình", "2012-09-05")));
        var res = confirm(b, mgr.accessToken());
        assertThat(res.get("written").asBoolean()).isTrue();
        assertThat(res.at("/summary/created").asInt()).isEqualTo(1);
        assertThat(res.at("/rows/0/tempPassword").isNull()).isTrue();

        long id = userId(email);
        assertThat(jdbc.queryForObject("select setup_pending from users where id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForObject("select password_hash from users where id = ?", String.class, id)).isNull();
        assertThat(jdbc.queryForObject("select display_name from user_profiles where user_id = ?", String.class, id)).isEqualTo("Trần Thị Bình");
        Instant expires = jdbc.queryForObject("select expires_at from user_course_enrollments where user_id = ? and course_id = ?",
                java.sql.Timestamp.class, id, c).toInstant();
        LocalDate until = LocalDate.parse((String) b.get("accessUntil"));
        assertThat(expires).isEqualTo(until.plusDays(1).atStartOfDay(VN).toInstant());
        assertThat(count("select count(*) from class_members where class_id = ? and user_id = ? and status = 'ACTIVE'", cls, id)).isEqualTo(1);
        assertThat(inviteTokenFor(email)).isNotBlank();

        String audit = jdbc.queryForObject("select after_value::text from audit_logs where action = 'STUDENT_PROVISION' and target_id = ?",
                String.class, String.valueOf(c));
        var log = json.readTree(audit);
        assertThat(log.get("created").asInt()).isEqualTo(1);
        assertThat(log.get("userIds").get(0).asLong()).isEqualTo(id);
        assertThat(audit).doesNotContain("token").doesNotContain("tempPassword");
        assertThat(count("select count(*) from audit_logs where action = 'CLASS_MEMBER_ASSIGN' and target_id = ?", String.valueOf(cls))).isEqualTo(1);
    }

    @Test
    void reimportingSameListChangesNothing() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long c = course("CLASS_BASED");
        long cls = newClass(c, 10);
        var b = batch(c, cls, "INVITE", null, List.of(row(2, newEmail(), "An", null), row(3, newEmail(), "Bình", null)));
        confirm(b, mgr.accessToken());
        int tokens = count("select count(*) from email_tokens where purpose = 'INVITE'");
        var again = confirm(b, mgr.accessToken());
        assertThat(again.get("written").asBoolean()).isFalse();
        assertThat(again.at("/summary/unchanged").asInt()).isEqualTo(2);
        assertThat(count("select count(*) from class_members where class_id = ?", cls)).isEqualTo(2);
        assertThat(count("select count(*) from email_tokens where purpose = 'INVITE'")).isEqualTo(tokens);
    }

    @Test
    void existingStudentKeepsPasswordAndLongerAccess() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var student = register(newEmail(), PASSWORD);
        long c = course("SELF_PACED");
        Instant later = LocalDate.now(VN).plusYears(2).atStartOfDay(VN).toInstant();
        jdbc.update("insert into user_course_enrollments (user_id, course_id, status, starts_at, expires_at) values (?, ?, 'ACTIVE', now(), ?)",
                student.id(), c, java.sql.Timestamp.from(later));
        var res = confirm(batch(c, null, "TEMP_PASSWORD", null, List.of(row(2, student.email(), "Tên mới", null))), mgr.accessToken());
        assertThat(res.at("/rows/0/status").asText()).isEqualTo("UNCHANGED");
        assertThat(jdbc.queryForObject("select expires_at from user_course_enrollments where user_id = ? and course_id = ?",
                java.sql.Timestamp.class, student.id(), c).toInstant()).isEqualTo(later);
        login(student.email(), PASSWORD); // mật khẩu cũ vẫn dùng được
    }

    @Test
    void allOrNothingWritesNothingWhileSkipInvalidWritesTheRest() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long c = course("SELF_PACED");
        String good = newEmail();
        var rows = List.of(row(2, good, "An", null), row(3, "sai", "B", null));
        var none = confirm(batch(c, null, "INVITE", "ALL_OR_NOTHING", rows), mgr.accessToken());
        assertThat(none.get("written").asBoolean()).isFalse();
        assertThat(userId(good)).isNull();
        var some = confirm(batch(c, null, "INVITE", "SKIP_INVALID", rows), mgr.accessToken());
        assertThat(some.get("written").asBoolean()).isTrue();
        assertThat(some.at("/summary/errors").asInt()).isEqualTo(1);
        assertThat(userId(good)).isNotNull();
    }

    @Test
    void classWithoutEnoughSeatsRejectsWholeBatch() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long c = course("CLASS_BASED");
        long cls = newClass(c, 1);
        String a = newEmail();
        var res = confirm(batch(c, cls, "INVITE", "SKIP_INVALID", List.of(row(2, a, "An", null), row(3, newEmail(), "Bình", null))),
                mgr.accessToken());
        assertThat(res.get("written").asBoolean()).isFalse();
        assertThat(res.get("batchErrorCode").asText()).isEqualTo("class_seats_short");
        assertThat(res.get("batchError").asText()).contains("has 1 seats left");
        assertThat(userId(a)).isNull();
    }

    @Test
    void studentInAnotherClassOfCourseIsRowError() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long c = course("CLASS_BASED");
        long first = newClass(c, 5);
        long second = newClass(c, 5);
        String email = newEmail();
        confirm(batch(c, first, "INVITE", null, List.of(row(2, email, "An", null))), mgr.accessToken());
        var res = body(postJson(BASE + "/check", batch(c, second, "INVITE", null, List.of(row(2, email, "An", null))), mgr.accessToken()));
        assertThat(res.at("/rows/0/errorCode").asText()).isEqualTo("row_in_other_class");
    }

    @Test
    void batchLevelInputIsValidated() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        long selfPaced = course("SELF_PACED");
        long classBased = course("CLASS_BASED");
        long otherClass = newClass(classBased, 5);
        var rows = List.of(row(2, newEmail(), "An", null));
        var past = batch(selfPaced, null, "INVITE", null, rows);
        past.put("accessUntil", LocalDate.now(VN).toString());
        postJson(BASE + "/check", past, mgr.accessToken()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.accessUntil").exists());
        postJson(BASE + "/check", batch(selfPaced, otherClass, "INVITE", null, rows), mgr.accessToken())
                .andExpect(jsonPath("$.error.details.classId").exists());
        postJson(BASE + "/check", batch(course("CLASS_BASED"), otherClass, "INVITE", null, rows), mgr.accessToken())
                .andExpect(jsonPath("$.error.detailCodes.classId").value("class_course_mismatch"));
    }

    @Test
    void excelPreviewReadsDateCellsAndTextDates() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        byte[] file;
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet("Học viên");
            Row h = sheet.createRow(0);
            h.createCell(0).setCellValue("Họ và tên");
            h.createCell(1).setCellValue("EMAIL");
            h.createCell(2).setCellValue("Ngày sinh");
            h.createCell(3).setCellValue("Tên đăng nhập");
            Row r1 = sheet.createRow(1);
            r1.createCell(3).setCellValue("an");
            r1.createCell(0).setCellValue("An");
            r1.createCell(1).setCellValue("an@example.com");
            var date = wb.createCellStyle();
            date.setDataFormat(wb.createDataFormat().getFormat("m/d/yy"));
            r1.createCell(2).setCellValue(LocalDate.of(2012, 9, 5));
            r1.getCell(2).setCellStyle(date);
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Bình");
            r2.createCell(1).setCellValue("binh@example.com");
            r2.createCell(2).setCellValue("05/09/2011");
            r2.createCell(3).setCellValue("binh.tran");
            wb.write(out);
            file = out.toByteArray();
        }
        var res = body(send(multipart(BASE + "/preview").file(new MockMultipartFile("file", "ds.xlsx", "application/octet-stream", file)),
                mgr.accessToken()).andExpect(status().isOk()));
        assertThat(res.at("/rows/0/dateOfBirth").asText()).isEqualTo("2012-09-05");
        assertThat(res.at("/rows/0/row").asInt()).isEqualTo(2);
        assertThat(res.at("/rows/1/dateOfBirth").asText()).isEqualTo("05/09/2011");
        assertThat(res.at("/rows/1/email").asText()).isEqualTo("binh@example.com");
        assertThat(res.at("/rows/1/username").asText()).isEqualTo("binh.tran");
    }

    @Test
    void templateDownloadsAndBrokenFileIsRejected() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        byte[] template = send(get(BASE + "/template.xlsx"), mgr.accessToken()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        // Mẫu chỉ có tiêu đề: đọc được nhưng chưa có học viên.
        send(multipart(BASE + "/preview").file(new MockMultipartFile("file", "m.xlsx", "application/octet-stream", template)), mgr.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_empty"));
        send(multipart(BASE + "/preview").file(new MockMultipartFile("file", "x.xlsx", "application/octet-stream", "khong phai excel".getBytes())),
                mgr.accessToken()).andExpect(jsonPath("$.error.code").value("import_file_invalid"));
    }

    @Test
    void oversizedBodyIsRejectedBeforeBinding() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String big = "x".repeat(1_100_000);
        postJson(BASE + "/check", Map.of("courseId", 1, "accessUntil", "2030-01-01", "rows", List.of(Map.of("email", big))), mgr.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("provision_too_large"));
    }
}
