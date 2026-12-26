package com.pps.smartenglish.placement;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** Trần chung toàn hệ thống không được chặn khách có link thi. */
@TestPropertySource(properties = "app.placement.guest-global-limit=1")
@Import(MutableClockConfig.class)
class PlacementGlobalLimitTest extends PlacementLiveFixtures {

    @Test
    void linkHolderIsNotBlockedByGlobalLimit() throws Exception {
        var bank = writingBank();
        String token = session(bank.bank(), java.util.Map.of("maxUses", 5)).token();
        guest(bank.bank(), null);
        post(PL, startBody(bank.bank(), null), newIp()).andExpect(status().isTooManyRequests());
        guest(bank.bank(), token);
    }
}
