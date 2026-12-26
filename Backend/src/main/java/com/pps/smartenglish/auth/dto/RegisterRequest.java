package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** D-208: tên đăng nhập bắt buộc, email không bắt buộc (bỏ trống thì null; có thì gửi thư xác thực). */
public record RegisterRequest(
        @NotBlank(message = "{register_username_required}")
        @Pattern(regexp = com.pps.smartenglish.auth.service.Usernames.REGEX, message = "{username_invalid}")
        String username,
        @Email(message = "{email_invalid}") @Size(max = 255, message = "{email_max}") String email,
        @NotBlank(message = "{password_required}") @Size(min = 8, message = "{password_min}")
        @Size(max = 200, message = "{password_input_too_long}") String password,
        @NotBlank(message = "{display_name_required}") @Size(max = 100, message = "{display_name_max}") String displayName,
        java.time.LocalDate dateOfBirth, Boolean termsAccepted, Boolean guardianConsent) {

    public RegisterRequest {
        username = username == null ? null : username.trim().toLowerCase(Locale.ROOT);
        email = email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
        displayName = displayName == null ? null : displayName.trim();
    }

    public ConsentInput consent() {
        return new ConsentInput(dateOfBirth, termsAccepted, guardianConsent);
    }
}
