package com.pps.smartenglish.auth.dto;

import com.pps.smartenglish.auth.service.Usernames;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/** DTO quản lý tài khoản (FR-ADM-07). */
public final class AccountAdminDtos {

    private AccountAdminDtos() {}

    public record LockRequest(@NotBlank(message = "Cần nhập lý do khóa") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {}

    /** Trường null = giữ nguyên; email chuỗi rỗng = bỏ email. */
    public record UpdateAccountRequest(
            @Size(max = 100, message = "Họ tên tối đa 100 ký tự") @Pattern(regexp = ".*\\S.*", message = "Họ tên không được để trống") String displayName,
            @Pattern(regexp = Usernames.REGEX, message = Usernames.RULE) String username,
            @Email(message = "Email không hợp lệ") @Pattern(regexp = "[^*]*", message = "Email đang là bản che, hãy nhập đầy đủ") @Size(max = 255, message = "Email tối đa 255 ký tự") String email,
            @NotBlank(message = "Cần nhập lý do") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {

        public UpdateAccountRequest {
            username = Usernames.normalize(username);
            email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    public record ResetPasswordRequest(@NotBlank(message = "Cần nhập lý do") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {}

    /** password chỉ trả về đúng một lần. expiresAt null khi là mật khẩu thường (nhân sự). */
    public record ResetPasswordResult(String username, String password, Instant expiresAt) {}

    /** email null khi tài khoản không có email (D-208). */
    public record AccountView(Long id, String username, String email, String displayName, List<String> roles, String status, Instant createdAt) {}
}
