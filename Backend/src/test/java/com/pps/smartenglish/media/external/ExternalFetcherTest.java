package com.pps.smartenglish.media.external;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.shared.error.ApiException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * PR 7d (D-204 Q1): tải link ngoài chặn SSRF. Máy chủ giả chạy ở 127.0.0.1; tên miền giả "cdn.test" được ánh xạ về đó và chỉ riêng
 * 127.0.0.1 được miễn chặn, mọi địa chỉ nội bộ khác vẫn bị {@link AddressGuard} chặn như thật.
 */
class ExternalFetcherTest {

    private static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();
    private static final MediaProperties.External FAST =
            new MediaProperties.External(Duration.ofSeconds(2), Duration.ofMillis(500), Duration.ofMillis(1500), 3, 1024);

    private LocalServer server;

    @BeforeEach
    void start() throws Exception {
        server = new LocalServer();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    /** Fetcher test: http cho máy chủ giả, DNS giả theo bảng, chỉ miễn chặn 127.0.0.1. */
    private static ExternalFetcher fetcher(MediaProperties.External cfg, Map<String, String[]> dns) {
        ExternalFetcher.HostLookup lookup = host -> {
            String[] ips = dns.get(host);
            if (ips == null) {
                return InetAddress.getAllByName(host); // IP viết thẳng trong link
            }
            InetAddress[] out = new InetAddress[ips.length];
            for (int i = 0; i < ips.length; i++) {
                out[i] = InetAddress.getByName(ips[i]);
            }
            return out;
        };
        return new ExternalFetcher(cfg, lookup, a -> !a.equals(LOOPBACK) && AddressGuard.isBlocked(a), true);
    }

    private static ExternalFetcher fetcher() {
        return fetcher(FAST, Map.of("cdn.test", new String[] {"127.0.0.1"}, "internal.test", new String[] {"192.168.1.5"},
                "mixed.test", new String[] {"127.0.0.1", "10.0.0.7"}));
    }

    private static String code(Runnable r) {
        return assertThrows(ApiException.class, r::run).getCode();
    }

    @Test
    void downloadsFromAllowedHost() {
        byte[] body = {1, 2, 3, 4};
        server.bytes("/a.png", "image/png", body);
        var f = fetcher().fetch(URI.create(server.url("cdn.test", "/a.png#frag")), 1024);
        assertArrayEquals(body, f.body());
        assertEquals("/a.png", f.finalUri().getPath());
    }

    @Test
    void followsRedirectOnSameAllowedHostAndRechecksEachHop() {
        server.bytes("/final.png", "image/png", new byte[] {9}).redirect("/start", server.url("cdn.test", "/final.png"));
        var f = fetcher().fetch(URI.create(server.url("cdn.test", "/start")), 1024);
        assertEquals("/final.png", f.finalUri().getPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:%d/a", "http://10.0.0.1:%d/a", "http://169.254.169.254:%d/latest/meta-data/",
            "http://[::1]:%d/a", "http://[fd00:ec2::254]:%d/a", "http://100.100.100.200:%d/a", "http://0.0.0.0:%d/a",
            "http://internal.test:%d/a", "http://mixed.test:%d/a"})
    void blocksInternalTargetsBeforeConnecting(String template) {
        // 127.0.0.1 viết thẳng vẫn bị chặn: chỉ tên miền giả được miễn, đúng như máy chủ thật luôn chặn loopback
        ExternalFetcher strict = new ExternalFetcher(FAST, InetAddress::getAllByName, AddressGuard::isBlocked, true);
        ExternalFetcher f = template.contains(".test") ? fetcher() : strict;
        String url = template.formatted(server.port());
        assertEquals("external_url_blocked", code(() -> f.fetch(URI.create(url), 1024)));
    }

    @Test
    void blocksRedirectToMetadataAndPrivateHosts() {
        server.redirect("/to-metadata", "http://169.254.169.254/latest/meta-data/iam/")
                .redirect("/to-internal", server.url("internal.test", "/secret"))
                .redirect("/to-loopback", "http://[::1]:" + server.port() + "/secret")
                .redirect("/to-ftp", "ftp://cdn.test/file");
        var f = fetcher();
        assertEquals("external_url_blocked", code(() -> f.fetch(URI.create(server.url("cdn.test", "/to-metadata")), 1024)));
        assertEquals("external_url_blocked", code(() -> f.fetch(URI.create(server.url("cdn.test", "/to-internal")), 1024)));
        assertEquals("external_url_blocked", code(() -> f.fetch(URI.create(server.url("cdn.test", "/to-loopback")), 1024)));
        assertEquals("external_url_invalid", code(() -> f.fetch(URI.create(server.url("cdn.test", "/to-ftp")), 1024)));
    }

    @Test
    void stopsAfterTooManyRedirects() {
        server.on("/loop", ex -> {
            ex.getResponseHeaders().add("Location", "/loop");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        assertEquals("external_too_many_redirects", code(() -> fetcher().fetch(URI.create(server.url("cdn.test", "/loop")), 1024)));
    }

    /** DNS rebinding: tên miền trả IP hợp lệ lần đầu, IP metadata các lần sau. Chỉ phân giải một lần và nối đúng IP đã kiểm. */
    @Test
    void resolvesOnceAndConnectsToTheCheckedAddress() {
        server.bytes("/a.mp3", "audio/mpeg", new byte[] {'I', 'D', '3'});
        var calls = new AtomicInteger();
        ExternalFetcher.HostLookup rebinding = host -> new InetAddress[] {
                calls.getAndIncrement() == 0 ? LOOPBACK : InetAddress.getByName("169.254.169.254")};
        var f = new ExternalFetcher(FAST, rebinding, a -> !a.equals(LOOPBACK) && AddressGuard.isBlocked(a), true);
        assertArrayEquals(new byte[] {'I', 'D', '3'}, f.fetch(URI.create(server.url("rebind.test", "/a.mp3")), 1024).body());
        assertEquals(1, calls.get());
        // lần tải sau, nếu phải nối mới thì phân giải lại và gặp IP metadata: bị chặn
        server.redirect("/again", server.url("rebind2.test", "/a.mp3"));
        var calls2 = new AtomicInteger();
        ExternalFetcher.HostLookup rebinding2 = host -> new InetAddress[] {
                host.equals("rebind.test") || calls2.getAndIncrement() > 0 ? LOOPBACK : InetAddress.getByName("169.254.169.254")};
        var f2 = new ExternalFetcher(FAST, rebinding2, a -> !a.equals(LOOPBACK) && AddressGuard.isBlocked(a), true);
        assertEquals("external_url_blocked", code(() -> f2.fetch(URI.create(server.url("rebind.test", "/again")), 1024)));
    }

    @Test
    void rejectsOversizeByContentLengthAndWhileStreaming() {
        server.bytes("/big", "image/png", new byte[2048]).on("/chunked", ex -> {
            ex.getResponseHeaders().add("Content-Type", "image/png");
            ex.sendResponseHeaders(200, 0); // chunked, không có Content-Length
            try (OutputStream out = ex.getResponseBody()) {
                for (int i = 0; i < 64; i++) {
                    out.write(new byte[512]);
                }
            } catch (java.io.IOException ignored) {
                // phía tải đã cắt kết nối
            }
        });
        var f = fetcher();
        assertEquals("external_too_large", code(() -> f.fetch(URI.create(server.url("cdn.test", "/big")), 1024)));
        assertEquals("external_too_large", code(() -> f.fetch(URI.create(server.url("cdn.test", "/chunked")), 1024)));
        // trần nhỏ hơn cấu hình do nơi gọi truyền vào cũng được áp
        server.bytes("/mid", "image/png", new byte[600]);
        assertEquals("external_too_large", code(() -> f.fetch(URI.create(server.url("cdn.test", "/mid")), 500)));
    }

    @Test
    void timesOutOnSilentServer() {
        server.on("/silent", ex -> {
            try {
                Thread.sleep(5000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            ex.close();
        });
        long t0 = System.nanoTime();
        assertEquals("external_timeout", code(() -> fetcher().fetch(URI.create(server.url("cdn.test", "/silent")), 1024)));
        assertTrue(Duration.ofNanos(System.nanoTime() - t0).toMillis() < 4000);
    }

    /** Máy chủ nhỏ giọt từng byte (mỗi lần đọc không quá timeout đọc) vẫn bị cắt khi hết hạn tổng. */
    @Test
    void totalDeadlineStopsTrickleServer() {
        server.on("/trickle", ex -> {
            ex.getResponseHeaders().add("Content-Type", "image/png");
            ex.sendResponseHeaders(200, 0);
            try (OutputStream out = ex.getResponseBody()) {
                for (int i = 0; i < 100; i++) {
                    out.write(1);
                    out.flush();
                    Thread.sleep(200);
                }
            } catch (Exception ignored) {
                // phía tải đã cắt kết nối
            }
        });
        long t0 = System.nanoTime();
        var big = new MediaProperties.External(Duration.ofSeconds(2), Duration.ofMillis(500), Duration.ofMillis(1500), 3, 1_000_000);
        var f = fetcher(big, Map.of("cdn.test", new String[] {"127.0.0.1"}));
        assertEquals("external_timeout", code(() -> f.fetch(URI.create(server.url("cdn.test", "/trickle")), 1_000_000)));
        assertTrue(Duration.ofNanos(System.nanoTime() - t0).toMillis() < 4000);
    }

    @Test
    void reportsHttpErrorsAndUnknownHosts() {
        server.on("/missing", ex -> LocalServer.send(ex, 404, "text/html", "nope".getBytes()));
        var f = fetcher(FAST, Map.of("cdn.test", new String[] {"127.0.0.1"}));
        assertEquals("external_fetch_failed", code(() -> f.fetch(URI.create(server.url("cdn.test", "/missing")), 1024)));
        ExternalFetcher.HostLookup none = host -> {
            throw new UnknownHostException(host);
        };
        var g = new ExternalFetcher(FAST, none, AddressGuard::isBlocked, true);
        assertEquals("external_host_unknown", code(() -> g.fetch(URI.create("http://nowhere.test/a"), 1024)));
    }

    /** Fetcher thật (không phải chế độ test): chỉ https cổng 443, không tài khoản trong link. */
    @Test
    void productionPolicyAcceptsOnlyHttpsOnDefaultPort() {
        var prod = new ExternalFetcher(FAST, InetAddress::getAllByName, AddressGuard::isBlocked, false);
        assertEquals("external_url_invalid", code(() -> prod.parse("http://example.com/a.png")));
        assertEquals("external_url_invalid", code(() -> prod.parse("ftp://example.com/a.png")));
        assertEquals("external_url_invalid", code(() -> prod.parse("file:///etc/passwd")));
        assertEquals("external_url_invalid", code(() -> prod.parse("https://example.com:8443/a.png")));
        assertEquals("external_url_invalid", code(() -> prod.parse("https://user:pass@example.com/a.png")));
        assertEquals("validation_failed", code(() -> prod.parse("https://exa mple.com/a.png")));
        assertEquals("validation_failed", code(() -> prod.parse("https://example.com/" + "a".repeat(2000))));
        assertEquals("https://example.com:443/a.png?x=1", prod.parse("  https://example.com:443/a.png?x=1#top ").toString());
        assertEquals("https://example.com/a%20b.png", prod.parse("https://example.com/a%20b.png").toString());
        // IP nội bộ viết thẳng trong link https bị chặn trước khi nối
        assertEquals("external_url_blocked", code(() -> prod.fetch(prod.parse("https://169.254.169.254/latest/meta-data/"), 1024)));
        assertEquals("external_url_blocked", code(() -> prod.fetch(prod.parse("https://localhost/a"), 1024)));
    }
}
