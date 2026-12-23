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

    public record LockRequest(@NotBlank(message = "{lock_reason_required}") @Size(max = 500, message = "{reason_max}") String reason) {}

    /** Trường null = giữ nguyên; email chuỗi rỗng = bỏ email. */
    public record UpdateAccountRequest(
            @Size(max = 100, message = "{full_name_max}") @Pattern(regexp = ".*\\S.*", message = "{full_name_blank}") String displayName,
            @Pattern(regexp = Usernames.REGEX, message = "{username_invalid}") String username,
            @Email(message = "{email_invalid}") @Pattern(regexp = "[^*]*", message = "{email_masked}") @Size(max = 255, message = "{email_max}") String email,
            @NotBlank(message = "{reason_required}") @Size(max = 500, message = "{reason_max}") String reason) {

        public UpdateAccountRequest {
            username = Usernames.normalize(username);
            email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    public record ResetPasswordRequest(@NotBlank(message = "{reason_required}") @Size(max = 500, message = "{reason_max}") String reason) {}

    /** password chỉ trả về đúng một lần. expiresAt null khi là mật khẩu thường (nhân sự). */
    public record ResetPasswordResult(String username, String password, Instant expiresAt) {}

    /** email null khi tài khoản không có email (D-208). */
    public record AccountView(Long id, String username, String email, String displayName, List<String> roles, String status, Instant createdAt) {}
}
