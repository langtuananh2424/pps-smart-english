package com.pps.smartenglish.ai.speaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.speaking.EngineModels.Audio;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tester #301 mục 3: mạch mở vì phản hồi sai hợp đồng phải chặn gọi engine rồi tự hồi khi engine trả đúng lại. */
class HttpSpeakingBreakerTesterTest {

    private static final Audio AUDIO = new Audio(() -> new ByteArrayInputStream(new byte[10]), 10);
    private static final String GOOD = "{\"no_signal\":false,\"ipa\":{\"words\":[{\"word\":\"hi\",\"score\":90,\"issues\":[]}]}}";
    private static final Duration OPEN = Duration.ofMillis(800);

    private final AtomicInteger hits = new AtomicInteger();
    private volatile String body;
    private HttpServer server;
    private HttpSpeakingEngineClient client;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            hits.incrementAndGet();
            ex.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
        var props = new SpeakingProperties("http", "http://127.0.0.1:" + server.getAddress().getPort(), "t", 2, Duration.ofSeconds(2),
                Duration.ofSeconds(5), Duration.ofMinutes(10), Duration.ofHours(1), 30, false, null, null, 9.0, Duration.ofSeconds(1), Duration.ofSeconds(5));
        client = new HttpSpeakingEngineClient(props, new ObjectMapper(), new AiProperties("fake", "m", "", 200, true, 1, false,
                Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofHours(2), Duration.ofSeconds(20), new AiProperties.Breaker(3, OPEN), null));
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private SpeakingEngineException broken() {
        body = "{}";
        return assertThrows(SpeakingEngineException.class, () -> client.analyze(AUDIO, List.of("hi")));
    }

    private void good() throws Exception {
        body = GOOD;
        assertEquals(1, client.analyze(AUDIO, List.of("hi")).words().size());
    }

    @Test
    void breakerOpensOnContractErrorsStopsCallingAndRecovers() throws Exception {
        for (int i = 0; i < 3; i++) {
            broken();
        }
        assertEquals(3, hits.get());
        assertNotNull(broken().deferFor(), "mạch mở: hoãn job chứ không tính là một lượt thử hỏng");
        assertEquals(3, hits.get(), "mạch mở thì không gọi engine");
        Thread.sleep(OPEN.toMillis() + 300);
        good();
        good();
        broken();
        good(); // một lỗi lẻ sau khi hồi không mở lại mạch
    }

    @Test
    void isolatedBadResponsesBetweenGoodOnesDoNotOpenTheBreakerForEveryone() throws Exception {
        for (int i = 0; i < 6; i++) {
            broken();
            broken();
            good();
        }
        assertEquals(18, hits.get());
    }

    @Test
    void noSignalIsAHealthyAnswerForTheBreaker() throws Exception {
        for (int i = 0; i < 4; i++) {
            broken();
            broken();
            body = "{\"audio\":{},\"no_signal\":true}";
            assertEquals(0, client.analyze(AUDIO, List.of("hi")).words().size());
        }
        assertEquals(12, hits.get());
    }
}
