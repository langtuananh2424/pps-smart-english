package com.pps.smartenglish.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.pps.smartenglish.auth.service.StudentAccounts;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.support.ApiTestBase;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Học viên được cấp riêng quyền phải được coi như nhân sự: giáo vụ không đặt lại mật khẩu hay nhập đè được. */
class StudentOverrideResetTest extends ApiTestBase {

    @Autowired StudentAccounts accounts;

    @Test
    void studentWithExtraPermissionCannotBeResetByTrainingStaff() throws Exception {
        String email = newEmail();
        var u = register(email, "Password123!");
        jdbc.update("insert into user_permission_overrides (user_id, permission_id, effect) "
                + "select ?, id, 'GRANT' from permissions where code = 'cms.manage'", u.id());
        String username = usernameFor(email);

        assertThrows(ApiException.class, () -> accounts.resetToTempPassword(username, new StudentAccounts.TempPassword("x", "hash")));
        assertEquals(StudentAccounts.Kind.STAFF, accounts.findByUsernames(Set.of(username)).get(username).kind());
    }
}
