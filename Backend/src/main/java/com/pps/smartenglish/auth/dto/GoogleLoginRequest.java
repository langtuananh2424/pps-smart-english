package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Ba trường sau chỉ cần khi Google tạo tài khoản mới (FR-AUTH-01, D-114). */
public record GoogleLoginRequest(@NotBlank(message = "{id_token_required}") @Size(max = 4096, message = "{invalid_token}") String idToken,
                                 LocalDate dateOfBirth, Boolean termsAccepted, Boolean guardianConsent) {

    public ConsentInput consent() {
        return new ConsentInput(dateOfBirth, termsAccepted, guardianConsent);
    }
}
