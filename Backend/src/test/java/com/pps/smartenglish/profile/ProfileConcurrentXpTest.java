package com.pps.smartenglish.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pps.smartenglish.profile.repository.UserProfileRepository;
import com.pps.smartenglish.support.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Lưu hồ sơ không được ghi đè XP cộng cùng lúc bằng SQL. */
class ProfileConcurrentXpTest extends ApiTestBase {

    @Autowired UserProfileRepository profiles;
    @Autowired PlatformTransactionManager txm;

    @Test
    void savingProfileKeepsXpAddedMeanwhile() throws Exception {
        long id = register(newEmail(), "Password123!").id();
        var other = new TransactionTemplate(txm);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        new TransactionTemplate(txm).executeWithoutResult(tx -> {
            var profile = profiles.findById(id).orElseThrow();
            other.executeWithoutResult(t -> jdbc.update("update user_profiles set xp = xp + 50 where user_id = ?", id));
            profile.setDisplayName("Tên mới");
        });

        assertEquals(50, count("select xp from user_profiles where user_id = ?", id));
    }
}
