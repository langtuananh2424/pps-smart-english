package com.pps.smartenglish.auth.service;

import com.pps.smartenglish.auth.domain.EmailToken.Purpose;
import com.pps.smartenglish.auth.domain.User;
import com.pps.smartenglish.auth.dto.RbacDtos.CreateStaff;
import com.pps.smartenglish.auth.dto.RbacDtos.CreatedStaff;
import com.pps.smartenglish.auth.repository.RoleRepository;
import com.pps.smartenglish.auth.repository.UserRepository;
import com.pps.smartenglish.auth.service.StudentAccounts.TempPassword;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * FR-ADM-04, D-234: tạo tài khoản nhân sự kèm vai trò. Mật khẩu do máy sinh, dùng được ngay và trả về đúng một lần để người tạo
 * giao lại (như đặt lại mật khẩu, D-233); nhật ký không chứa mật khẩu.
 */
@Service
public class StaffAccountService {

    private final AccountFactory factory;
    private final StudentAccounts passwords;
    private final UserRepository users;
    private final RoleRepository roles;
    private final EmailTokenService emailTokens;
    private final AuditRecorder audit;
    private final TransactionTemplate tx;

    StaffAccountService(AccountFactory factory, StudentAccounts passwords, UserRepository users, RoleRepository roles,
                        EmailTokenService emailTokens, AuditRecorder audit, TransactionTemplate tx) {
        this.factory = factory;
        this.passwords = passwords;
        this.users = users;
        this.roles = roles;
        this.emailTokens = emailTokens;
        this.audit = audit;
        this.tx = tx;
    }

    public CreatedStaff create(CreateStaff req) {
        List<String> codes = req.roleCodes().stream().distinct().toList();
        for (String code : codes) {
            if ("STUDENT".equals(code) || !roles.existsByCode(code)) {
                throw ApiException.validation("roleCodes", "Không phải vai trò nhân sự: " + code);
            }
        }
        requireFree(req);
        TempPassword pw = passwords.newTempPasswords(1).get(0); // BCrypt chậm: băm ngoài transaction
        try {
            return tx.execute(s -> insert(req, codes, pw));
        } catch (DataIntegrityViolationException e) { // hai request cùng tên hoặc email đua nhau
            throw new ApiException(HttpStatus.CONFLICT, "conflict", "Tên đăng nhập hoặc email đã được sử dụng");
        }
    }

    private void requireFree(CreateStaff req) {
        if (users.existsByUsername(req.username())) {
            throw AuthService.taken("username", "Tên đăng nhập đã được sử dụng");
        }
        if (req.email() != null && users.existsByEmail(req.email())) {
            throw AuthService.taken("email", "Email đã được sử dụng");
        }
    }

    private CreatedStaff insert(CreateStaff req, List<String> codes, TempPassword pw) {
        String name = req.displayName().strip();
        User u = factory.createStaff(req.username(), req.email(), pw.hash(), null, name, codes, AccountAdminService.actor());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("displayName", name);
        after.put("username", u.getUsername());
        after.put("email", u.getEmail());
        after.put("roles", codes);
        audit.record("CREATE", "USER", u.getId(), null, after, req.reason().strip());
        if (u.hasEmail()) {
            emailTokens.issueAndSend(u.getId(), u.getEmail(), Purpose.VERIFY);
        }
        return new CreatedStaff(u.getId(), u.getUsername(), pw.plain());
    }
}
