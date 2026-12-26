package com.pps.smartenglish.retention.push;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.domain.PushSubscription;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/** Máy chủ push treo: mỗi lần gửi trả FAILED đúng hạn và đóng kết nối, không tích lại. */
class WebPushSenderTest {

    @Test
    void hangingServerTimesOutAndConnectionsAreReleased() throws Exception {
        List<Socket> accepted = new CopyOnWriteArrayList<>();
        try (var server = new ServerSocket(0)) {
            Thread.ofVirtual().start(() -> {
                try {
                    while (true) {
                        accepted.add(server.accept());
                    }
                } catch (IOException closed) {
                    // test kết thúc
                }
            });
            var server256 = keys();
            var client = keys();
            var push = new RetentionProperties.Push(List.of(), 2, server256[0], server256[1], "mailto:a@b.c",
                    Duration.ofMillis(500), Duration.ofMillis(500));
            var subscription = new PushSubscription(1L, "http://127.0.0.1:" + server.getLocalPort() + "/p",
                    new ObjectMapper().createObjectNode().put("p256dh", client[0]).put("auth", base64(new byte[16])), Instant.now());
            try (var sender = new WebPushSender(push)) {
                assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
                    for (int i = 0; i < 4; i++) {
                        assertEquals(PushSender.Result.FAILED, sender.send(subscription, "{}", Duration.ofMinutes(1)));
                    }
                });
                assertEquals(4, accepted.size());
                for (var socket : accepted) {
                    socket.setSoTimeout(5_000);
                    socket.getInputStream().readAllBytes(); // về EOF khi client đã đóng; còn mở thì hết hạn đọc và fail
                }
            }
        } finally {
            for (var socket : new ArrayList<>(accepted)) {
                socket.close();
            }
        }
    }

    /** [khóa công khai, khóa riêng] P-256 dạng base64url như VAPID. */
    private static String[] keys() throws Exception {
        var generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var pair = generator.generateKeyPair();
        var point = ((ECPublicKey) pair.getPublic()).getW();
        byte[] pub = new byte[65];
        pub[0] = 4;
        copy(point.getAffineX().toByteArray(), pub, 1);
        copy(point.getAffineY().toByteArray(), pub, 33);
        byte[] priv = new byte[32];
        copy(((ECPrivateKey) pair.getPrivate()).getS().toByteArray(), priv, 0);
        return new String[] {base64(pub), base64(priv)};
    }

    /** Số 32 byte không dấu, căn phải. */
    private static void copy(byte[] number, byte[] into, int at) {
        byte[] bytes = number.length > 32 ? Arrays.copyOfRange(number, number.length - 32, number.length) : number;
        System.arraycopy(bytes, 0, into, at + 32 - bytes.length, bytes.length);
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
