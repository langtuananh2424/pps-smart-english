package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.Locale;

/** identifier là tên đăng nhập hoặc email (có '@' thì là email, D-208); không phân biệt hoa thường. */
public record LoginRequest(
        @NotBlank(message = "Tên đăng nhập hoặc email là bắt buộc") String identifier,
        @NotBlank(message = "Mật khẩu là bắt buộc") String password) {

    public LoginRequest {
        identifier = identifier == null ? null : identifier.trim().toLowerCase(Locale.ROOT);
    }
}
