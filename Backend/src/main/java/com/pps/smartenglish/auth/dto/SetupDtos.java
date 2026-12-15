package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** FR-AUTH-04: thiết lập tài khoản lần đầu (D-206). */
public final class SetupDtos {

    private SetupDtos() {}

    public record CompleteSetup(
            @NotBlank(message = "Mật khẩu mới là bắt buộc") @Size(min = 8, message = "Mật khẩu tối thiểu 8 ký tự") String newPassword,
            LocalDate dateOfBirth, Boolean termsAccepted, Boolean guardianConsent) {

        public ConsentInput consent() {
            return new ConsentInput(dateOfBirth, termsAccepted, guardianConsent);
        }
    }

    public record CompleteInvite(
            @NotBlank(message = "Liên kết không hợp lệ") @Size(max = 200, message = "Liên kết không hợp lệ") String token,
            @NotBlank(message = "Mật khẩu mới là bắt buộc") @Size(min = 8, message = "Mật khẩu tối thiểu 8 ký tự") String newPassword,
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
