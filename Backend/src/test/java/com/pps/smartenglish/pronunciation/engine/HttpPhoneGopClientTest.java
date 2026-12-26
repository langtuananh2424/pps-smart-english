package com.pps.smartenglish.pronunciation.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** D-242: đọc phản hồi của /v1/phone-gop, cấu hình thiếu URL và ngắt mạch. */
class HttpPhoneGopClientTest {

    private static final AiProperties AI = new AiProperties("fake", "m", "", 200, true, 1, false, Duration.ofSeconds(5), Duration.ofSeconds(60), Duration.ofHours(2),
            Duration.ofSeconds(20), new AiProperties.Breaker(5, Duration.ofSeconds(30)), null);

    @Test
    void openCircuitReportsBusyWithoutCallingTheEngine() throws Exception {
        var hits = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/phone-gop", ex -> {
            hits.incrementAndGet();
            ex.getRequestBody().readAllBytes();
            ex.sendResponseHeaders(503, -1);
            ex.close();
        });
        server.start();
        try {
            var client = new HttpPhoneGopClient(new PronunciationProperties(1, 30, 80, new PronunciationProperties.Engine("http",
                    "http://127.0.0.1:" + server.getAddress().getPort(), "", Duration.ofSeconds(1), Duration.ofSeconds(2), 1, 1000)), AI);
            for (int i = 0; i < 7; i++) {
                assertThrows(PhoneGopException.class, () -> client.score(new byte[44], "k"));
            }
            assertEquals(5, hits.get());
        } finally {
            server.stop(0);
        }
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void parsesPhonesSilenceAndTooShort() throws Exception {
        var r = HttpPhoneGopClient.parse(JSON.readTree("""
                {"phones":[{"phone":"k","gop":-0.25,"heard":"ɡ"},{"phone":"æ","gop":0,"heard":null}],"deviation":0.3,"frames":40}"""), 12);
        assertEquals(2, r.phones().size());
        assertEquals("ɡ", r.phones().get(0).heard());
        assertNull(r.phones().get(1).heard());
        assertEquals(-0.25, r.phones().get(0).gop());
        assertEquals(0.3, r.deviation());
        assertEquals(12, r.engineMillis());
        assertTrue(HttpPhoneGopClient.parse(JSON.readTree("{\"no_signal\":true}"), 1).noSignal());
        assertTrue(HttpPhoneGopClient.parse(JSON.readTree("{\"too_short\":true}"), 1).tooShort());
        assertThrows(IllegalStateException.class, () -> HttpPhoneGopClient.parse(JSON.readTree("{\"phones\":[{\"phone\":\"k\"}]}"), 1));
    }

    @Test
    void missingUrlIsAnEngineErrorNotACrash() {
        var props = new PronunciationProperties(1, 30, 80, new PronunciationProperties.Engine("http", "", "", Duration.ofSeconds(1),
                Duration.ofSeconds(1), 1, 1000));
        var e = assertThrows(PhoneGopException.class, () -> new HttpPhoneGopClient(props, AI).score(new byte[44], "k æ t"));
        assertTrue(!e.unknownPhone());
    }
}
