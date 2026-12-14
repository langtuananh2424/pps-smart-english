package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** HV-ACC-02: đổi mật khẩu khi đang đăng nhập. */
public record ChangePasswordRequest(
        @NotBlank(message = "Nhập mật khẩu hiện tại") String currentPassword,
        @NotBlank(message = "Nhập mật khẩu mới")
        @Size(min = 8, message = "Mật khẩu mới tối thiểu 8 ký tự") String newPassword) {}
