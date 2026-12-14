package com.pps.smartenglish.media.external;

import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.shared.error.ApiException;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * PR 7d (D-204 Q1): tải một file từ link ngoài, chặn SSRF.
 * <ul>
 *   <li>Chỉ https, cổng 443, không có tài khoản trong link.</li>
 *   <li>DNS phân giải một lần trong DnsResolver: có bất kỳ IP nào bị {@link AddressGuard} chặn thì từ chối cả tên; thư viện nối đúng các
 *       IP vừa kiểm, nên tên miền đổi IP giữa lúc kiểm và lúc nối (DNS rebinding) không lách được.</li>
 *   <li>Tự đi theo chuyển hướng, tối đa maxRedirects, mỗi bước kiểm lại link và IP.</li>
 *   <li>Timeout nối, timeout đọc và hạn tổng (hủy kết nối khi hết hạn, chống máy chủ nhỏ giọt); trần dung lượng khi đọc; không giải nén
 *       gzip; không dùng proxy hệ thống, không cookie.</li>
 * </ul>
 */
@Component
public class ExternalFetcher {

    /** Nội dung đã tải và link cuối sau chuyển hướng; loại file do MediaSniffer quyết định, không theo Content-Type. */
    public record Fetched(byte[] body, URI finalUri) {}

    /** Tra DNS; tách ra để test giả lập tên miền trỏ về IP nội bộ. */
    @FunctionalInterface
    public interface HostLookup {
        InetAddress[] lookup(String host) throws UnknownHostException;
    }

    private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);
    private static final int MAX_URL = 2000;

    private final MediaProperties.External cfg;
    private final boolean plainHttpForTest;
    private final CloseableHttpClient client;
    private final ScheduledExecutorService timers = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "external-fetch-timer");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    ExternalFetcher(MediaProperties props) {
        this(props.external(), InetAddress::getAllByName, AddressGuard::isBlocked, false);
    }

    /** plainHttpForTest: chỉ test dùng, cho phép http và cổng bất kỳ để chạy máy chủ giả cục bộ; kiểm IP vẫn như thật. */
    ExternalFetcher(MediaProperties.External cfg, HostLookup lookup, Predicate<InetAddress> blocked, boolean plainHttpForTest) {
        this.cfg = cfg;
        this.plainHttpForTest = plainHttpForTest;
        DnsResolver dns = new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                InetAddress[] all = lookup.lookup(host);
                if (all == null || all.length == 0) {
                    throw new UnknownHostException(host);
                }
                for (InetAddress a : all) {
                    if (blocked.test(a)) {
                        throw new AddressGuard.BlockedAddressException(host);
                    }
                }
                return all;
            }

            @Override
            public String resolveCanonicalHostname(String host) {
                return host;
            }
        };
        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(dns)
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.of(cfg.connectTimeout()))
                        .setSocketTimeout(Timeout.of(cfg.readTimeout()))
                        .build())
                .build();
        this.client = HttpClients.custom()
                .setConnectionManager(connections)
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.of(cfg.readTimeout())).build())
                .disableRedirectHandling()
                .disableContentCompression()
                .disableAutomaticRetries()
                .disableCookieManagement()
                .disableAuthCaching()
                .setUserAgent("PPS-SmartEnglish-MediaFetcher/1.0")
                .build();
    }

    /** Kiểm link người soạn dán (https, cổng, tài khoản, độ dài); trả URI đã bỏ #fragment. */
    public URI parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.validation("url", "Hãy dán link");
        }
        String s = raw.strip();
        if (s.length() > MAX_URL) {
            throw ApiException.validation("url", "Link dài quá " + MAX_URL + " ký tự");
        }
        try {
            return check(new URI(s));
        } catch (URISyntaxException e) {
            throw ApiException.validation("url", "Link không hợp lệ");
        }
    }

    private URI check(URI u) {
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        boolean schemeOk = "https".equals(scheme) || plainHttpForTest && "http".equals(scheme);
        if (!schemeOk) {
            throw bad("external_url_invalid", "Chỉ nhận link https");
        }
        if (u.getHost() == null || u.getHost().isBlank()) {
            throw bad("external_url_invalid", "Link không có tên máy chủ hợp lệ");
        }
        if (u.getRawUserInfo() != null) {
            throw bad("external_url_invalid", "Link không được chứa tài khoản hoặc mật khẩu");
        }
        if (!plainHttpForTest && u.getPort() != -1 && u.getPort() != 443) {
            throw bad("external_url_invalid", "Chỉ nhận link https cổng mặc định (443)");
        }
        if (u.getRawFragment() == null) {
            return u.normalize();
        }
        String text = u.toString();
        return URI.create(text.substring(0, text.indexOf('#'))).normalize();
    }

    /** Tải về tối đa maxBytes (lấy min với trần của cấu hình). Mọi lỗi mạng, chặn địa chỉ, quá cỡ, quá hạn đều là 400 có mã riêng. */
    public Fetched fetch(URI start, long maxBytes) {
        long cap = Math.min(maxBytes, cfg.maxBytes());
        long deadline = System.nanoTime() + cfg.totalTimeout().toNanos();
        URI uri = check(start);
        for (int hop = 0; ; hop++) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw timeout();
            }
            var get = new HttpGet(uri);
            get.setHeader("Accept", "image/*, audio/*;q=0.9, */*;q=0.1");
            ScheduledFuture<?> timer = timers.schedule(get::cancel, remaining, TimeUnit.NANOSECONDS);
            ClassicHttpResponse res = null;
            try {
                res = client.executeOpen(null, get, null);
                int code = res.getCode();
                if (REDIRECTS.contains(code)) {
                    Header location = res.getFirstHeader("Location");
                    if (location == null) {
                        throw bad("external_fetch_failed", "Máy chủ ngoài chuyển hướng nhưng không nói tới đâu");
                    }
                    if (hop >= cfg.maxRedirects()) {
                        throw bad("external_too_many_redirects", "Link chuyển hướng quá " + cfg.maxRedirects() + " lần");
                    }
                    uri = check(resolve(uri, location.getValue()));
                    continue;
                }
                if (code != 200) {
                    throw bad("external_fetch_failed", "Máy chủ ngoài trả mã HTTP " + code);
                }
                HttpEntity entity = res.getEntity();
                if (entity == null) {
                    throw bad("external_fetch_failed", "Máy chủ ngoài không trả nội dung");
                }
                if (entity.getContentLength() > cap) {
                    throw tooLarge(cap);
                }
                return new Fetched(readCapped(entity.getContent(), cap), uri);
            } catch (IOException e) {
                throw mapIo(e, System.nanoTime() - deadline >= 0);
            } finally {
                timer.cancel(false);
                discard(get, res);
            }
        }
    }

    /** Hủy rồi mới đóng: đóng thường sẽ đọc nốt thân phản hồi (có thể rất lớn hoặc nhỏ giọt) để tái dùng kết nối. */
    private static void discard(HttpGet get, ClassicHttpResponse res) {
        get.cancel();
        if (res != null) {
            try {
                res.close();
            } catch (IOException ignored) {
                // kết nối đã bị hủy, lỗi đóng không còn ý nghĩa
            }
        }
    }

    private static URI resolve(URI base, String location) {
        try {
            return base.resolve(new URI(location.strip()));
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw bad("external_fetch_failed", "Máy chủ ngoài chuyển hướng tới link không hợp lệ");
        }
    }

    private static byte[] readCapped(InputStream in, long cap) throws IOException {
        var out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        long total = 0;
        for (int n; (n = in.read(buf)) != -1; ) {
            total += n;
            if (total > cap) {
                throw tooLarge(cap);
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static ApiException mapIo(IOException e, boolean deadlinePassed) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof AddressGuard.BlockedAddressException) {
                return bad("external_url_blocked", "Không được tải từ địa chỉ nội bộ hoặc dành riêng");
            }
        }
        if (deadlinePassed || e instanceof SocketTimeoutException || e.getCause() instanceof SocketTimeoutException
                || e instanceof org.apache.hc.client5.http.ConnectTimeoutException) {
            return timeout();
        }
        if (e instanceof UnknownHostException) {
            return bad("external_host_unknown", "Không tìm thấy máy chủ của link");
        }
        return bad("external_fetch_failed", "Không tải được link, hãy kiểm tra lại");
    }

    private static ApiException timeout() {
        return bad("external_timeout", "Máy chủ ngoài phản hồi quá lâu");
    }

    private static ApiException tooLarge(long cap) {
        return bad("external_too_large", "File vượt " + cap / 1024 / 1024 + " MB");
    }

    private static ApiException bad(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }

    @PreDestroy
    void close() throws IOException {
        timers.shutdownNow();
        client.close();
    }
}
