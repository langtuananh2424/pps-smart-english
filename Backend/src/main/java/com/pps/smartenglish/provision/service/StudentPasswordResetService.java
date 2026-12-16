package com.pps.smartenglish.provision.service;

import com.pps.smartenglish.auth.service.StudentAccounts;
import com.pps.smartenglish.auth.service.StudentAccounts.Reset;
import com.pps.smartenglish.auth.service.StudentAccounts.TempPassword;
import com.pps.smartenglish.auth.service.Usernames;
import com.pps.smartenglish.profile.service.ProfileService;
import com.pps.smartenglish.provision.dto.ProvisionDtos.PasswordReset;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D-208: học viên không có email thì không tự đặt lại mật khẩu được, giáo vụ cấp lại mật khẩu tạm theo tên đăng nhập. Tài khoản
 * quay về trạng thái chờ thiết lập nên lần đăng nhập tới học viên phải tự đặt mật khẩu mới.
 */
@Service
public class StudentPasswordResetService {

    private final StudentAccounts accounts;
    private final ProfileService profiles;
    private final AuditRecorder audit;
    private final TransactionTemplate tx;

    StudentPasswordResetService(StudentAccounts accounts, ProfileService profiles, AuditRecorder audit, PlatformTransactionManager txm) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.audit = audit;
        this.tx = new TransactionTemplate(txm);
    }

    public PasswordReset reset(String rawUsername) {
        String username = Usernames.normalize(rawUsername);
        if (username == null || username.isEmpty()) {
            throw ApiException.validation("username", "Nhập tên đăng nhập của học viên");
        }
        TempPassword pw = accounts.newTempPasswords(1).get(0); // BCrypt chậm: băm ngoài transaction
        Reset r = tx.execute(s -> {
            Reset done = accounts.resetToTempPassword(username, pw);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("username", done.username());
            after.put("expiresAt", done.expiresAt().toString());
            audit.record("STUDENT_TEMP_PASSWORD_RESET", "USER", done.userId(), null, after);
            return done;
        });
        return new PasswordReset(r.username(), profiles.displayName(r.userId()), r.tempPassword(), r.expiresAt());
    }
}
