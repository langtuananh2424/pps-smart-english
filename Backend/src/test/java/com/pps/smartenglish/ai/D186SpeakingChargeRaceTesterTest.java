package com.pps.smartenglish.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.ai.speaking.FakeSpeakingEngineClient;
import com.pps.smartenglish.support.FakeStorageConfig.FakeStorage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Tester: lockUser đổi sang FOR NO KEY UPDATE. Các lượt complete Speaking đồng thời của cùng user (mỗi lượt insert ai_jobs giữ KEY SHARE
 * trên users rồi khóa user) không được deadlock (500) và không được cùng tiêu lượt cuối.
 */
class D186SpeakingChargeRaceTesterTest extends AiTestSupport {

    @Autowired FakeStorage storage;
    @Autowired FakeSpeakingEngineClient engine;

    @BeforeEach
    void setUp() {
        defaultWeights(); // SPEAKING_PART = 2
        engine.reset();
    }

    private static byte[] wav(double seconds) {
        int data = (int) (seconds * 32000);
        var b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + data).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 1).putInt(16000).putInt(32000).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(data);
        return b.array();
    }

    @Test
    void concurrentCompletesOfOneUserNeverOverspendTheLastCharge() throws Exception {
        for (int round = 0; round < 3; round++) {
            var u = student(4); // đủ cho đúng 2 part (trọng số 2)
            long q = question(bank(true), "SPEAKING", 1, "Describe a trip.", "{\"part\":1,\"prompt\":\"Describe a trip.\"}", "{}");
            int n = 4;
            List<Long> ids = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                guard.resetRateLimit(u.id());
                long id = idOf(postJson("/api/speaking/submissions", u, Map.of("questionId", q)).andExpect(status().isCreated()), "submissionId");
                storage.put(jdbc.queryForObject("select object_key from speaking_submissions where id = ?", String.class, id), wav(5));
                ids.add(id);
            }
            guard.resetRateLimit(u.id());
            var pool = Executors.newFixedThreadPool(n);
            var gate = new CountDownLatch(1);
            List<Integer> codes = new ArrayList<>();
            try {
                List<Callable<Integer>> calls = ids.stream().<Callable<Integer>>map(id -> () -> {
                    gate.await();
                    return postJson("/api/speaking/submissions/" + id + "/complete", u, Map.of()).andReturn().getResponse().getStatus();
                }).toList();
                var futures = calls.stream().map(pool::submit).toList();
                gate.countDown();
                for (var f : futures) {
                    codes.add(f.get());
                }
            } finally {
                pool.shutdown();
            }
            assertTrue(codes.stream().allMatch(c -> c == 202 || c == 402 || c == 429), "round " + round + " codes " + codes);
            long ok = codes.stream().filter(c -> c == 202).count();
            assertEquals(4 - 2 * ok, balance(u), "codes " + codes);
            assertTrue(balance(u) >= 0, "codes " + codes);
            assertEquals(ok, count("select count(*) from ai_jobs where user_id = ? and kind = 'SPEAKING_GRADE'", u.id()));
            assertEquals(-2 * ok, count("select coalesce(sum(delta), 0) from ai_quota_ledger where user_id = ? and reason = 'GRADING'", u.id()));
            assertTrue(ok <= 2, "codes " + codes);
        }
    }
}
