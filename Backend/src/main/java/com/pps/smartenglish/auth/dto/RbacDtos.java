package com.pps.smartenglish.auth.dto;

import com.pps.smartenglish.auth.service.Usernames;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

/** DTO phân quyền (FR-ADM-04): yêu cầu và phản hồi của màn bảng chọn quyền. */
public final class RbacDtos {

    private RbacDtos() {}

    // ---- yêu cầu ----

    public record CreateRole(@NotBlank(message = "{required}") @Pattern(regexp = "[A-Z][A-Z_]{1,49}", message = "{role_code_format}") String code,
                             @NotBlank(message = "{required}") @Size(max = 100, message = "{text_max}") String name,
                             @NotNull(message = "{required}") List<String> permissions) {}

    /** email vắng mặt hoặc rỗng = không có email. */
    public record CreateStaff(
            @NotBlank(message = "{full_name_required}") @Size(max = 100, message = "{full_name_max}") String displayName,
            @NotNull(message = "{username_required}") @Pattern(regexp = Usernames.REGEX, message = "{username_invalid}") String username,
            @Email(message = "{email_invalid}") @Size(max = 255, message = "{email_max}") String email,
            @NotEmpty(message = "{roles_required}") @Size(max = 50, message = "{items_max}") List<@NotNull(message = "{required}") String> roleCodes,
            @NotBlank(message = "{reason_required}") @Size(max = 500, message = "{reason_max}") String reason) {

        public CreateStaff {
            username = Usernames.normalize(username);
            email = email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    /** Sửa vai trò: trường vắng mặt thì giữ nguyên. */
    public record UpdateRole(@Size(max = 100, message = "{text_max}") @Pattern(regexp = "(?s).*\\S.*", message = "{not_blank}") String name,
                             List<@NotNull(message = "{required}") String> permissions) {}

    public record SetRolePermissions(@NotNull(message = "{required}") List<String> permissions) {}

    public record AssignRole(@NotBlank(message = "{required}") String roleCode) {}

    /** effect: GRANT hoặc REVOKE. expiresAt null = không hết hạn; nếu có thì phải sau thời điểm hiện tại. */
    public record SetOverride(@NotBlank(message = "{required}") @Pattern(regexp = "GRANT|REVOKE", message = "{effect_invalid}") String effect,
                              Instant expiresAt) {}

    // ---- phản hồi ----

    public record PermissionView(String code, String module, String description) {}

    /** builtIn: vai trò mặc định, không xóa được. */
    public record RoleView(Long id, String code, String name, List<String> permissions, long memberCount, boolean builtIn) {}

    /** Một nhân sự trong danh sách (có ít nhất một role khác STUDENT). */
    public record StaffView(Long id, String username, String email, String displayName, List<String> roles, String status) {}

    /** password chỉ trả về đúng một lần. */
    public record CreatedStaff(Long id, String username, String password) {}

    public record MyPermissions(List<String> permissions) {}

    public record OverrideView(String permission, String effect, Instant expiresAt, Long grantedBy) {}

    /** effective = hợp quyền các role − REVOKE còn hạn + GRANT còn hạn. */
    public record UserAccess(Long userId, List<String> roles, List<OverrideView> overrides, List<String> effective) {}
}
