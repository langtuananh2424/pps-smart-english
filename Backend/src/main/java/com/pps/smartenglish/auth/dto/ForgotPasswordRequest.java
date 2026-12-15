package com.pps.smartenglish.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** identifier: tên đăng nhập hoặc email (D-208); nhận cả trường cũ "email" cho client chưa cập nhật. */
public record ForgotPasswordRequest(
        @JsonAlias("email") @NotBlank(message = "Nhập tên đăng nhập hoặc email")
        @Size(max = 255, message = "Tên đăng nhập hoặc email quá dài") String identifier) {

    public ForgotPasswordRequest {
        identifier = identifier == null ? null : identifier.trim().toLowerCase(Locale.ROOT);
    }
}
