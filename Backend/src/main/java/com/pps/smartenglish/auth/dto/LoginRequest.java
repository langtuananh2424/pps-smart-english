package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.Locale;

/** identifier là tên đăng nhập hoặc email (có '@' thì là email, D-208); không phân biệt hoa thường. */
public record LoginRequest(
        @NotBlank(message = "{login_identifier_required}") String identifier,
        @NotBlank(message = "{password_required}") String password) {

    public LoginRequest {
        identifier = identifier == null ? null : identifier.trim().toLowerCase(Locale.ROOT);
    }
}
