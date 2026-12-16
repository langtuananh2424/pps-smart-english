package com.pps.smartenglish.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** DTO quản lý tài khoản (FR-ADM-07). */
public final class AccountAdminDtos {

    private AccountAdminDtos() {}

    public record LockRequest(@NotBlank(message = "Cần nhập lý do khóa") @Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {}

    /** email null khi tài khoản không có email (D-208). */
    public record AccountView(Long id, String username, String email, String displayName, List<String> roles, String status, Instant createdAt) {}
}
