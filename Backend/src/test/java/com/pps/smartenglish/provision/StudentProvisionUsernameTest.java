package com.pps.smartenglish.provision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** D-208: cấp tài khoản theo tên đăng nhập, email không bắt buộc; giáo vụ cấp lại mật khẩu tạm cho học viên không có email. */
class StudentProvisionUsernameTest extends ProvisionTestBase {

    @Test
    void tempPasswordWithoutEmailCreatesAccountThatLogsInByUsername() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String username = newUsername();
        var res = confirm(batch(course("SELF_PACED"), null, "TEMP_PASSWORD", null, List.of(row(2, username.toUpperCase(), "", "An", null))),
                mgr.accessToken());
        assertThat(res.get("written").asBoolean()).isTrue();
        assertThat(res.at("/rows/0/username").asText()).isEqualTo(username);
        assertThat(count("select count(*) from users where username = ? and email is null", username)).isEqualTo(1);

        post("/api/auth/login", Map.of("identifier", username, "password", res.at("/rows/0/tempPassword").asText()), newIp())
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(true));
    }

    @Test
    void inviteNeedsAnEmailAndRowsAreCheckedByUsername() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var existing = register(newEmail(), PASSWORD);
        var other = register(newEmail(), PASSWORD);
        long c = course("SELF_PACED");
        String a = newUsername();
        var rows = List.of(
                row(2, a, null, "An", null),                                      // lời mời mà không có email
                row(3, null, newEmail(), "Bình", null),                           // thiếu tên đăng nhập
                row(4, "co dau", null, "Chi", null),                              // sai luật
                row(5, newUsername(), other.email(), "Dũng", null),               // email đã thuộc tài khoản khác
                row(6, usernameFor(existing.email()), newEmail(), "Em", null),    // email khác email của tài khoản
                row(7, usernameFor(existing.email()).toUpperCase(), "", "Em", null)); // trùng tên đăng nhập dòng 6
        var res = body(postJson(BASE + "/check", batch(c, null, "INVITE", null, rows), mgr.accessToken()).andExpect(status().isOk()));
        assertThat(res.at("/rows/0/errorCode").asText()).isEqualTo("row_invite_needs_email");
        assertThat(res.at("/rows/1/errorCode").asText()).isEqualTo("row_username_missing");
        assertThat(res.at("/rows/2/errorCode").asText()).isEqualTo("username_invalid");
        assertThat(res.at("/rows/3/errorCode").asText()).isEqualTo("row_email_owned");
        assertThat(res.at("/rows/3/error").asText()).contains(usernameFor(other.email()));
        assertThat(res.at("/rows/4/errorCode").asText()).isEqualTo("row_email_mismatch");
        assertThat(res.at("/rows/5/errorCode").asText()).isEqualTo("row_username_duplicate");
        assertThat(res.at("/rows/5/error").asText()).contains("row 6");

        // cùng tên đăng nhập, để trống email: dùng tài khoản có sẵn
        var reuse = body(postJson(BASE + "/check", batch(c, null, "INVITE", null, List.of(row(2, usernameFor(existing.email()), null, null, null))),
                mgr.accessToken()));
        assertThat(reuse.at("/rows/0/status").asText()).isEqualTo("EXISTING");
        assertThat(reuse.at("/rows/0/email").asText()).isEqualTo(com.pps.smartenglish.shared.web.EmailMask.mask(existing.email()));
    }

    @Test
    void excelWithoutUsernameColumnIsRejected() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        byte[] file;
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet("Học viên");
            sheet.createRow(0).createCell(0).setCellValue("Email");
            sheet.createRow(1).createCell(0).setCellValue("an@example.com");
            wb.write(out);
            file = out.toByteArray();
        }
        send(MockMvcRequestBuilders.multipart(BASE + "/preview").file(new MockMultipartFile("file", "cu.xlsx", "application/octet-stream", file)),
                mgr.accessToken()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("import_no_username_column"));
    }

    @Test
    void staffResetsTempPasswordForStudentWithoutEmail() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        String username = newUsername();
        post("/api/auth/register", Map.of("username", username, "password", PASSWORD, "displayName", "Không email",
                "dateOfBirth", "2000-01-01", "termsAccepted", true), newIp()).andExpect(status().isCreated());
        var before = login(username, PASSWORD);

        var res = body(postJson(BASE + "/reset-password", Map.of("username", " " + username.toUpperCase()), mgr.accessToken())
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")));
        String temp = res.get("tempPassword").asText();
        assertThat(res.get("username").asText()).isEqualTo(username);
        assertThat(res.get("displayName").asText()).isEqualTo("Không email");
        assertThat(res.get("expiresAt").asText()).isNotBlank();
        assertThat(temp).hasSize(10);

        // mật khẩu cũ và mọi phiên cũ hết hiệu lực; đăng nhập bằng mật khẩu tạm phải thiết lập lại
        post("/api/auth/login", Map.of("identifier", username, "password", PASSWORD), newIp()).andExpect(status().isUnauthorized());
        post("/api/auth/refresh", null, newIp(), new jakarta.servlet.http.Cookie("refresh_token", before.refreshToken()))
                .andExpect(status().isUnauthorized());
        post("/api/auth/login", Map.of("identifier", username, "password", temp), newIp())
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.setupRequired").value(true));
        assertThat(count("select count(*) from audit_logs where action = 'STUDENT_TEMP_PASSWORD_RESET' and target_id = ?",
                String.valueOf(before.id()))).isEqualTo(1);
        assertThat(count("select count(*) from audit_logs where action = 'STUDENT_TEMP_PASSWORD_RESET' and after_value::text like ?",
                "%" + temp + "%")).isZero();
    }

    @Test
    void resetRejectsStaffUnknownAndCallersWithoutPermission() throws Exception {
        var mgr = withRole("TRAINING_MANAGER");
        var teacher = withRole("TEACHER");
        postJson(BASE + "/reset-password", Map.of("username", usernameFor(teacher.email())), mgr.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.username").exists());
        postJson(BASE + "/reset-password", Map.of("username", newUsername()), mgr.accessToken())
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.details.username").exists());
        var student = register(newEmail(), PASSWORD);
        postJson(BASE + "/reset-password", Map.of("username", usernameFor(student.email())), teacher.accessToken())
                .andExpect(status().isForbidden());
        postJson(BASE + "/reset-password", Map.of("username", usernameFor(student.email())), student.accessToken())
                .andExpect(status().isForbidden());
        login(student.email(), PASSWORD);
        send(get("/api/me"), student.accessToken()).andExpect(status().isOk());
    }
}
