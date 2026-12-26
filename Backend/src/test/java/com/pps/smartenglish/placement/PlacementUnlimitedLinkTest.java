package com.pps.smartenglish.placement;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.support.MutableClockConfig;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/** Trần chung toàn hệ thống không được chặn khách có link thi. */
@TestPropertySource(properties = "app.placement.guest-global-limit=2") // khác PlacementGlobalLimitTest để không dùng chung context và bộ đếm
@Import(MutableClockConfig.class)
class PlacementUnlimitedLinkTest extends PlacementLiveFixtures {

    @Test
    void unlimitedLinkIsStillCapped() throws Exception {
        var bank = writingBank();
        String token = session(bank.bank()).token();
        guest(bank.bank(), token);
        guest(bank.bank(), token); // trần chung = 2: khách sau phải bị chặn
        post(PL, startBody(bank.bank(), token), newIp()).andExpect(status().isTooManyRequests());
    }
}
