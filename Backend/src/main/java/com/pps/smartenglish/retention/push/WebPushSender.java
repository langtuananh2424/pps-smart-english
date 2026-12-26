package com.pps.smartenglish.retention.push;

import com.pps.smartenglish.retention.config.RetentionProperties;
import com.pps.smartenglish.retention.domain.PushSubscription;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.time.Duration;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.client.RedirectStrategy;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.impl.nio.client.CloseableHttpAsyncClient;
import org.apache.http.impl.nio.client.HttpAsyncClients;
import org.apache.http.protocol.HttpContext;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Web Push chuẩn VAPID. Một HTTP client dùng chung, có timeout và trần kết nối: thư viện web-push tạo client mới mỗi lần gửi
 * nên máy chủ push treo làm rò luồng và socket. Không theo redirect vì host đã kiểm theo danh sách cho phép.
 */
class WebPushSender implements PushSender, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(WebPushSender.class);

    private final PushService service; // chỉ dùng để mã hóa và ký yêu cầu
    private final CloseableHttpAsyncClient client;
    private final Duration deadline;

    WebPushSender(RetentionProperties.Push push) throws GeneralSecurityException {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        this.service = new PushService(push.vapidPublicKey(), push.vapidPrivateKey(), push.vapidSubject());
        int connect = (int) push.connectTimeout().toMillis();
        var config = RequestConfig.custom().setConnectTimeout(connect).setConnectionRequestTimeout(connect)
                .setSocketTimeout((int) push.readTimeout().toMillis()).build();
        this.client = HttpAsyncClients.custom().useSystemProperties().setDefaultRequestConfig(config)
                .setMaxConnTotal(push.concurrency()).setMaxConnPerRoute(push.concurrency())
                .disableCookieManagement().setRedirectStrategy(new NoRedirect()).build();
        this.client.start();
        this.deadline = push.connectTimeout().plus(push.readTimeout());
    }

    @Override
    public Result send(PushSubscription s, String payloadJson, Duration ttl) {
        Future<HttpResponse> pending = null;
        try {
            var keys = s.getKeys();
            var notification = new Notification(s.getEndpoint(), keys.path("p256dh").asText(), keys.path("auth").asText(),
                    payloadJson.getBytes(StandardCharsets.UTF_8), (int) ttl.toSeconds());
            pending = client.execute(service.preparePost(notification, Encoding.AES128GCM), null);
            int code = pending.get(deadline.toMillis(), TimeUnit.MILLISECONDS).getStatusLine().getStatusCode();
            if (code >= 200 && code < 300) {
                return Result.SENT;
            }
            return code == 404 || code == 410 ? Result.GONE : Result.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        } catch (Exception e) { // gồm timeout, lỗi kết nối, khóa người nhận sai định dạng
            log.warn("Push send failed: {}", e.getClass().getSimpleName()); // endpoint là bí mật của người dùng nên không log
            return Result.FAILED;
        } finally {
            if (pending != null && !pending.isDone()) {
                pending.cancel(true); // hủy để trả kết nối
            }
        }
    }

    @Override
    public void close() throws IOException {
        client.close();
    }

    private static final class NoRedirect implements RedirectStrategy {

        @Override
        public boolean isRedirected(HttpRequest request, HttpResponse response, HttpContext context) {
            return false;
        }

        @Override
        public HttpUriRequest getRedirect(HttpRequest request, HttpResponse response, HttpContext context) {
            throw new UnsupportedOperationException();
        }
    }
}
