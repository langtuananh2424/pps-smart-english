package com.pps.smartenglish.pronunciation.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.ai.config.AiProperties;
import com.pps.smartenglish.ai.provider.CircuitBreaker;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * POST multipart {audio, phones} tới /v1/phone-gop của speaking engine (D-242). Học viên đang chờ nên không xếp hàng lâu: hết chỗ
 * thì báo bận ngay. Không log token và nội dung phản hồi.
 */
@Component
@ConditionalOnProperty(prefix = "app.pronunciation.engine", name = "mode", havingValue = "http", matchIfMissing = true)
class HttpPhoneGopClient implements PhoneGopClient {

    private final String baseUrl;
    private final String token;
    private final Semaphore slots;
    private final RestClient http;
    private final CircuitBreaker breaker;

    HttpPhoneGopClient(PronunciationProperties props, AiProperties ai) {
        this.breaker = new CircuitBreaker(ai.breaker().failures(), ai.breaker().open());
        var e = props.engine();
        this.baseUrl = e.url().replaceAll("/+$", "");
        this.token = e.token();
        this.slots = new Semaphore(Math.max(1, e.maxConcurrent()), true);
        // Engine chạy uvicorn: request kèm "Upgrade: h2c" (mặc định của JDK) bị mất body (như HttpSpeakingEngineClient).
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(e.connectTimeout()).build());
        factory.setReadTimeout(e.readTimeout());
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public PhoneGop score(byte[] wav, String phones) throws PhoneGopException {
        if (baseUrl.isEmpty()) {
            throw new PhoneGopException("ENGINE_URL is not configured", false, null);
        }
        if (!slots.tryAcquire()) {
            throw new PhoneGopException("Engine is busy", false, null);
        }
        if (breaker.tryAcquire().isPresent()) {
            slots.release();
            throw new PhoneGopException("Engine is busy", false, null);
        }
        long t0 = System.nanoTime();
        boolean healthy = false;
        try {
            var form = new LinkedMultiValueMap<String, Object>();
            form.add("audio", new ByteArrayResource(wav) {
                @Override
                public String getFilename() {
                    return "word.wav";
                }
            });
            form.add("phones", phones);
            JsonNode r = http.post().uri(baseUrl + "/v1/phone-gop").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(JsonNode.class);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            if (r == null) {
                throw new PhoneGopException("Engine returned an empty response", false, null);
            }
            var result = parse(r, ms);
            healthy = true;
            return result;
        } catch (RestClientResponseException e) {
            // 422 kèm "unknown_phone": chuỗi âm có token mô hình không có (bộ token trong IpaPhones lệch vocab.json của engine)
            int status = e.getStatusCode().value();
            healthy = status < 500 && status != 408 && status != 429;
            boolean unknown = e.getStatusCode().value() == 422 && e.getResponseBodyAsString().contains("unknown_phone");
            throw new PhoneGopException("Engine returned error " + e.getStatusCode().value(), unknown, e);
        } catch (ResourceAccessException e) {
            throw new PhoneGopException("Cannot reach the engine or timed out", false, e);
        } catch (PhoneGopException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new PhoneGopException("Engine response is unreadable", false, e);
        } finally {
            breaker.record(healthy);
            slots.release();
        }
    }

    static PhoneGop parse(JsonNode r, long ms) {
        if (r.path("no_signal").asBoolean(false)) {
            return PhoneGop.silent(ms);
        }
        if (r.path("too_short").asBoolean(false)) {
            return PhoneGop.tooShort(ms);
        }
        List<PhoneGop.Phone> phones = new ArrayList<>();
        for (JsonNode p : r.path("phones")) {
            if (!p.path("gop").isNumber() || !p.path("phone").isTextual()) {
                throw new IllegalStateException("phones[] is missing phone/gop");
            }
            JsonNode heard = p.path("heard");
            phones.add(new PhoneGop.Phone(p.get("phone").asText(), p.get("gop").asDouble(), heard.isTextual() ? heard.asText() : null));
        }
        return new PhoneGop(phones, r.path("deviation").asDouble(0), false, false, ms);
    }
}
