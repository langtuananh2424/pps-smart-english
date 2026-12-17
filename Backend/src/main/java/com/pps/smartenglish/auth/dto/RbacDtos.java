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

    public record CreateRole(@NotBlank @Pattern(regexp = "[A-Z][A-Z_]{1,49}", message = "Mã role dạng IN_HOA_GACH_DUOI") String code,
                             @NotBlank @Size(max = 100) String name,
                             @NotNull List<String> permissions) {}

    /** email vắng mặt hoặc rỗng = không có email. */
    public record CreateStaff(
            @NotBlank(message = "Cần nhập họ tên") @Size(max = 100, message = "Họ tên tối đa 100 ký tự") String displayName,
            @NotNull(message = "Cần nhập tên đăng nhập") @Pattern(regexp = Usernames.REGEX, message = Usernames.RULE) String username,
            @Email(message = "Email không hợp lệ") @Size(max = 255, message = "Email tối đa 255 ký tự") String email,
            @NotEmpty(message = "Chọn ít nhất một vai trò") @Size(max = 50) List<@NotNull String> roleCodes,
            @NotBlank(message = "Cần nhập lý do") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {

        public CreateStaff {
            username = Usernames.normalize(username);
            email = email == null || email.isBlank() ? null : email.strip().toLowerCase(Locale.ROOT);
        }
    }

    /** Sửa vai trò: trường vắng mặt thì giữ nguyên. */
    public record UpdateRole(@Size(max = 100) @Pattern(regexp = "(?s).*\\S.*", message = "Không được để trống") String name,
                             List<@NotNull String> permissions) {}

    public record SetRolePermissions(@NotNull List<String> permissions) {}

    public record AssignRole(@NotBlank String roleCode) {}

    /** effect: GRANT hoặc REVOKE. expiresAt null = không hết hạn; nếu có thì phải sau thời điểm hiện tại. */
    public record SetOverride(@NotBlank @Pattern(regexp = "GRANT|REVOKE", message = "Phải là GRANT hoặc REVOKE") String effect,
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
