package com.pps.smartenglish.ai.speaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.speaking.EngineModels.Audio;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Giữ chỗ engine: lỗi giữa chừng hay mạch mở đều phải trả chỗ và xóa dấu trên luồng (luồng AI dùng lại). */
class EngineReservationTesterTest {

    private static HttpSpeakingEngineClient client(int slots, int failures) {
        var props = new SpeakingProperties("http", "http://127.0.0.1:1", "t", slots, Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofMinutes(10),
                Duration.ofHours(1), 30, false, null, null, 9.0, Duration.ofMillis(50), Duration.ofSeconds(5));
        return new HttpSpeakingEngineClient(props, new ObjectMapper(), new AiProperties("fake", "m", "", 200, true, 1, false,
                Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofHours(2), Duration.ofSeconds(20),
                new AiProperties.Breaker(failures, Duration.ofMinutes(5)), null));
    }

    private static final Audio AUDIO = new Audio(() -> new ByteArrayInputStream(new byte[1]), 1);

    @Test
    void failedCallsAlwaysReturnTheSlotAndClearTheThread() throws Exception {
        var client = client(1, 3);
        for (int i = 0; i < 10; i++) { // 3 lần lỗi mạng rồi mạch mở
            assertThrows(SpeakingEngineException.class, () -> {
                try (var slot = client.reserve()) {
                    client.transcribe(AUDIO);
                }
            });
            assertThrows(IllegalStateException.class, () -> {
                try (var slot = client.reserve()) {
                    throw new IllegalStateException("lỗi trong lúc giữ chỗ");
                }
            });
            assertEquals(null, ((ThreadLocal<?>) ReflectionTestUtils.getField(client, "reserved")).get());
        }
        // luồng đã trả chỗ thì lời gọi sau phải xin chỗ lại, không đi lậu bằng dấu cũ
        var hold = new Thread(() -> assertDoesReserve(client));
        hold.start();
        hold.join();
        var busy = assertThrows(SpeakingEngineException.class, () -> client.analyze(AUDIO, List.of("a")));
        assertEquals("Engine is busy", busy.getMessage());
        assertNotNull(busy.deferFor());
    }

    private static void assertDoesReserve(HttpSpeakingEngineClient client) {
        try {
            client.reserve(); // cố ý không trả
        } catch (SpeakingEngineException e) {
            throw new AssertionError(e);
        }
    }
}
