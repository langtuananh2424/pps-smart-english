package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/** D-208: tên đăng nhập bắt buộc, email không bắt buộc (bỏ trống thì null; có thì gửi thư xác thực). */
public record RegisterRequest(
        @NotBlank(message = "Tên đăng nhập là bắt buộc")
        @Pattern(regexp = com.pps.smartenglish.auth.service.Usernames.REGEX, message = com.pps.smartenglish.auth.service.Usernames.RULE)
        String username,
        @Email(message = "Email không hợp lệ") @Size(max = 255, message = "Email tối đa 255 ký tự") String email,
        @NotBlank(message = "Mật khẩu là bắt buộc") @Size(min = 8, message = "Mật khẩu tối thiểu 8 ký tự") String password,
        @NotBlank(message = "Tên hiển thị là bắt buộc") @Size(max = 100, message = "Tên hiển thị tối đa 100 ký tự") String displayName,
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
