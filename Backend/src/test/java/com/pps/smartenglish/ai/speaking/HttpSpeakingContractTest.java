package com.pps.smartenglish.ai.speaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.speaking.EngineModels.Audio;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** FR-AI-03, FR-AI-04, D-48: phản hồi sai hợp đồng của engine phải là lỗi thử lại được, không thành điểm 0. */
public class HttpSpeakingContractTest {

    private static final Audio AUDIO = new Audio(() -> new ByteArrayInputStream(new byte[10]), 10);
    private static final String GOOD_WORD = "{\"word\":\"hi\",\"start\":0.1,\"end\":0.5,\"probability\":0.9}";

    /** Engine cục bộ trả cùng một thân cho mọi đường dẫn; dùng xong gọi close. */
    public record Stub(SpeakingEngineClient client, HttpServer server) implements AutoCloseable {
        @Override
        public void close() {
            server.stop(0);
        }
    }

    public static Stub stub(String contentType, String body, int breakerFailures) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            ex.getRequestBody().readAllBytes();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", contentType);
            ex.sendResponseHeaders(200, bytes.length);
            ex.getResponseBody().write(bytes);
            ex.close();
        });
        server.start();
        var props = new SpeakingProperties("http", "http://127.0.0.1:" + server.getAddress().getPort(), "t", 2, Duration.ofSeconds(2),
                Duration.ofSeconds(5), Duration.ofMinutes(10), Duration.ofHours(1), 30, false, new SpeakingProperties.Unclear(3, 5, 0.5, 0.5),
                null, 9.0, Duration.ofSeconds(1), Duration.ofSeconds(5));
        var ai = new AiProperties("fake", "m", "", 200, true, 1, false, Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofHours(2),
                Duration.ofSeconds(20), new AiProperties.Breaker(breakerFailures, Duration.ofSeconds(30)), null);
        return new Stub(new HttpSpeakingEngineClient(props, new ObjectMapper(), ai), server);
    }

    private static void assertContractError(String body, boolean analyze) throws Exception {
        try (var s = stub("application/json", body, 50)) {
            var e = assertThrows(SpeakingEngineException.class, () -> {
                if (analyze) {
                    s.client().analyze(AUDIO, List.of("hi"));
                } else {
                    s.client().transcribe(AUDIO);
                }
            }, body);
            assertTrue(e.isRetryable(), body);
            assertEquals("Engine response is missing required fields", e.getMessage(), body);
        }
    }

    @Test
    void brokenTranscriptIsRetryableError() throws Exception {
        assertContractError("{}", false);
        assertContractError("{\"text\":\"a\",\"words\":null}", false);
        assertContractError("{\"words\":{}}", false);
        for (String broken : List.of("\"word\":\"hi\"", "\"word\":1", "\"start\":0.1", "\"start\":\"0.1\"", "\"end\":0.5",
                "\"end\":null", "\"probability\":0.9", "\"probability\":\"x\"")) {
            boolean missing = GOOD_WORD.contains(broken);
            String word = missing ? GOOD_WORD.replace(broken, "\"other\":1")
                    : GOOD_WORD.replaceAll("\"" + broken.split("\"")[1] + "\":[^,}]+", broken);
            assertContractError("{\"words\":[" + word + "]}", false);
        }
    }

    @Test
    void brokenAnalysisIsRetryableError() throws Exception {
        for (String body : List.of("{}", "{\"no_signal\":false}", "{\"ipa\":{\"words\":[]}}", "{\"ipa\":{\"words\":null}}",
                "{\"ipa\":{\"words\":[{\"word\":\"hi\"}]}}", "{\"ipa\":{\"words\":[{\"score\":null}]}}",
                "{\"ipa\":{\"words\":[{\"score\":\"90\"}]}}", "{\"ipa\":{\"words\":[{\"score\":101}]}}",
                "{\"ipa\":{\"words\":[{\"word\":5,\"score\":50}]}}")) {
            assertContractError(body, true);
        }
    }

    @Test
    void htmlAnswerIsRetryableError() throws Exception {
        try (var s = stub("text/html", "<html>gateway</html>", 50)) {
            var e = assertThrows(SpeakingEngineException.class, () -> s.client().transcribe(AUDIO));
            assertTrue(e.isRetryable());
            assertFalse(e.getMessage().contains("gateway"));
        }
    }

    @Test
    void silenceAndNoSignalAreValidAndNullTextIsEmpty() throws Exception {
        try (var s = stub("application/json", "{\"text\":null,\"words\":[]}", 50)) {
            var t = s.client().transcribe(AUDIO);
            assertEquals("", t.text());
            assertTrue(t.words().isEmpty());
        }
        try (var s = stub("application/json", "{\"audio\":{},\"no_signal\":true}", 50)) {
            assertTrue(s.client().analyze(AUDIO, List.of("hi")).words().isEmpty());
        }
    }

    @Test
    void contractErrorCountsAgainstTheCircuitBreaker() throws Exception {
        try (var s = stub("application/json", "{}", 1)) {
            assertThrows(SpeakingEngineException.class, () -> s.client().transcribe(AUDIO));
            var open = assertThrows(SpeakingEngineException.class, () -> s.client().transcribe(AUDIO));
            assertTrue(open.deferFor() != null, "mạch phải mở sau phản hồi sai hợp đồng");
        }
    }
}
