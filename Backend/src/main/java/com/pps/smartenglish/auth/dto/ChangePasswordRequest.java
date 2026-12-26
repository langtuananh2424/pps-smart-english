package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** HV-ACC-02: đổi mật khẩu khi đang đăng nhập. */
public record ChangePasswordRequest(
        @NotBlank(message = "{current_password_required}")
        @Size(max = 200, message = "{password_input_too_long}") String currentPassword,
        @NotBlank(message = "{new_password_required}")
        @Size(min = 8, message = "{new_password_min}")
        @Size(max = 200, message = "{password_input_too_long}") String newPassword) {}
