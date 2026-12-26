package com.pps.smartenglish.auth.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.pps.smartenglish.shared.error.ApiException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class GoogleKeyTimeoutTest {

    private static String part(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Máy chủ khóa nhận kết nối nhưng không trả lời: đăng nhập phải thất bại theo timeout, không treo luồng. */
    @Test
    void silentKeyServerDoesNotHangLogin() throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var verifier = new NimbusGoogleTokenVerifier("client", "", "http://127.0.0.1:" + server.getLocalPort() + "/certs",
                    Duration.ofMillis(500), Duration.ofMillis(500));
            String token = part("{\"alg\":\"RS256\",\"kid\":\"k\"}") + "." + part("{\"sub\":\"1\"}") + "." + part("sig");

            assertTimeoutPreemptively(Duration.ofSeconds(10),
                    () -> assertThrows(ApiException.class, () -> verifier.verify(token)));
        }
    }
}
