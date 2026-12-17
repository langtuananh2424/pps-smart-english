package com.pps.smartenglish.auth.controller;

import com.pps.smartenglish.auth.dto.AccountAdminDtos.AccountView;
import com.pps.smartenglish.auth.dto.AccountAdminDtos.LockRequest;
import com.pps.smartenglish.auth.service.AccountAdminService;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** FR-ADM-07: cần quyền user.lock (SecurityConfig). */
@RestController
class AccountAdminController {

    private final AccountAdminService accounts;

    AccountAdminController(AccountAdminService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/api/admin/accounts")
    CursorPage<AccountView> list(@RequestParam(required = false) String q, @RequestParam(required = false) String role,
                                 @RequestParam(required = false) String status, @RequestParam(required = false) String page,
                                 @RequestParam(required = false) String limit, @RequestParam(required = false) String cursor) {
        return accounts.list(q, role, status, page, limit, cursor);
    }

    @PostMapping("/api/admin/users/{id}/lock")
    AccountView lock(@PathVariable String id, @Valid @RequestBody LockRequest req) {
        return accounts.lock(userId(id), req.reason());
    }

    @PostMapping("/api/admin/users/{id}/unlock")
    AccountView unlock(@PathVariable String id) {
        return accounts.unlock(userId(id));
    }

    private static long userId(String raw) {
        return PathId.parse(raw, "user_not_found", "Không tìm thấy tài khoản");
    }
}
