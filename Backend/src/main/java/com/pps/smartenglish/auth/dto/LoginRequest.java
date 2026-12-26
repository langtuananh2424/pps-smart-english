package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** identifier là tên đăng nhập hoặc email (có '@' thì là email, D-208); không phân biệt hoa thường. */
public record LoginRequest(
        @NotBlank(message = "{login_identifier_required}")
        @Size(max = 255, message = "{identifier_too_long}") String identifier,
        @NotBlank(message = "{password_required}") @Size(max = 200, message = "{password_input_too_long}") String password) {

    public LoginRequest {
        identifier = identifier == null ? null : identifier.trim().toLowerCase(Locale.ROOT);
    }
}
