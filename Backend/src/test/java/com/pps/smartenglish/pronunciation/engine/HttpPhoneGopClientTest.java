package com.pps.smartenglish.pronunciation.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** D-242: đọc phản hồi của /v1/phone-gop và cấu hình thiếu URL. */
class HttpPhoneGopClientTest {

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
        var e = assertThrows(PhoneGopException.class, () -> new HttpPhoneGopClient(props).score(new byte[44], "k æ t"));
        assertTrue(!e.unknownPhone());
    }
}
