package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** FR-AUTH-04: thiết lập tài khoản lần đầu (D-206). */
public final class SetupDtos {

    private SetupDtos() {}

    public record CompleteSetup(
            @NotBlank(message = "{new_password_mandatory}") @Size(min = 8, message = "{password_min}")
            @Size(max = 200, message = "{password_input_too_long}") String newPassword,
            LocalDate dateOfBirth, Boolean termsAccepted, Boolean guardianConsent) {

        public ConsentInput consent() {
            return new ConsentInput(dateOfBirth, termsAccepted, guardianConsent);
        }
    }

    public record CompleteInvite(
            @NotBlank(message = "{invite_link_invalid}") @Size(max = 200, message = "{invite_link_invalid}") String token,
            @NotBlank(message = "{new_password_mandatory}") @Size(min = 8, message = "{password_min}")
            @Size(max = 200, message = "{password_input_too_long}") String newPassword,
            LocalDate dateOfBirth, Boolean termsAccepted, Boolean guardianConsent) {

        public ConsentInput consent() {
            return new ConsentInput(dateOfBirth, termsAccepted, guardianConsent);
        }
    }

    /** Điền sẵn màn thiết lập mở từ link mời. */
    public record InviteInfo(String username, String email, String displayName, LocalDate dateOfBirth) {}

    /** Thông tin điền sẵn cho học viên đang đăng nhập (mật khẩu tạm). */
    public record SetupInfo(String username, String email, String displayName, LocalDate dateOfBirth, boolean setupRequired) {}
}
