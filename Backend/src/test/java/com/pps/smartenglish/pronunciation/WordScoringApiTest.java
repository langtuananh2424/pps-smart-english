package com.pps.smartenglish.pronunciation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pps.smartenglish.pronunciation.engine.FakePhoneGopClient;
import com.pps.smartenglish.pronunciation.engine.PhoneGop;
import com.pps.smartenglish.support.ApiTestBase;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** D-242: học viên gửi đoạn đọc một từ, máy chủ chấm qua engine (bản giả) và trả điểm theo công thức của gop.ts. */
class WordScoringApiTest extends ApiTestBase {

    private static final String PASSWORD = "Password123!";
    private static final String URL = "/api/me/pronunciation/score";

    @Autowired FakePhoneGopClient engine;

    @AfterEach
    void resetEngine() {
        engine.reset();
    }

    /** WAV tối thiểu: header RIFF/WAVE 44 byte và vài mẫu; engine giả không đọc nội dung. */
    private static byte[] wav(int extra) {
        byte[] b = new byte[44 + extra];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, b, 0, 4);
        System.arraycopy("WAVE".getBytes(StandardCharsets.US_ASCII), 0, b, 8, 4);
        return b;
    }

    private ResultActions score(Account u, byte[] audio, String phones) throws Exception {
        var req = multipart(URL).file(new MockMultipartFile("audio", "word.wav", "audio/wav", audio));
        if (phones != null) {
            req.param("phones", phones);
        }
        return send(req, u == null ? null : u.accessToken());
    }

    @Test
    void scoresEveryPhoneLikeTheWebFormula() throws Exception {
        var u = register(newEmail(), PASSWORD);
        engine.respondWith((audio, phones) -> new PhoneGop(List.of(
                new PhoneGop.Phone("h", 0, null),
                new PhoneGop.Phone("ə", Math.log(0.5), "ɛ"), // nghe thành âm khác
                new PhoneGop.Phone("l", Math.log(0.9), "<pad>"), // token đặc biệt: không báo nghe nhầm
                new PhoneGop.Phone("oʊ", 0.2, "oʊ")), // GOP dương (làm tròn số) bị chặn ở 0
                0.12, false, false, 321));
        score(u, wav(320), " h  ə l oʊ ").andExpect(status().isOk())
                .andExpect(jsonPath("$.wordScore").value(85)) // (100 + 50 + 90 + 100) / 4
                .andExpect(jsonPath("$.phones.length()").value(4))
                .andExpect(jsonPath("$.phones[1].phone").value("ə"))
                .andExpect(jsonPath("$.phones[1].score").value(50))
                .andExpect(jsonPath("$.phones[1].heardAs").value("ɛ"))
                .andExpect(jsonPath("$.phones[2].score").value(90))
                .andExpect(jsonPath("$.phones[2].heardAs").doesNotExist())
                .andExpect(jsonPath("$.phones[3].gop").value(0.0))
                .andExpect(jsonPath("$.phones[3].heardAs").doesNotExist())
                .andExpect(jsonPath("$.deviation").value(0.12))
                .andExpect(jsonPath("$.engineMs").value(321))
                .andExpect(header().string("Server-Timing", org.hamcrest.Matchers.startsWith("engine;dur=321, total;dur=")));
    }

    @Test
    void rejectsBadInputBeforeCallingTheEngine() throws Exception {
        var u = register(newEmail(), PASSWORD);
        score(u, wav(10), "HH AH L OW").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("unknown_phone"));
        score(u, wav(10), "").andExpect(status().isBadRequest());
        score(u, wav(10), null).andExpect(status().isBadRequest());
        score(u, "not a wav file at all, just some text here....".getBytes(StandardCharsets.UTF_8), "k æ t")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("audio_invalid"));
        score(u, wav(300_000), "k æ t").andExpect(status().isPayloadTooLarge());
        assertEquals(0, engine.calls());
        score(null, wav(10), "k æ t").andExpect(status().isUnauthorized());
        assertEquals(0, engine.calls());
    }

    @Test
    void silenceEngineErrorsAndUnknownTokensMapToTheWebErrorCodes() throws Exception {
        var u = register(newEmail(), PASSWORD);
        engine.respondWith((audio, phones) -> PhoneGop.silent(5));
        score(u, wav(10), "k æ t").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("too_short"));
        engine.respondWith((audio, phones) -> PhoneGop.tooShort(5));
        score(u, wav(10), "k æ t").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("too_short"));
        engine.respondWith((audio, phones) -> null);
        score(u, wav(10), "k æ t").andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.error.code").value("model_unavailable"));
        // engine trả số âm khác chuỗi đích: không tin kết quả
        engine.respondWith((audio, phones) -> new PhoneGop(List.of(new PhoneGop.Phone("k", 0, null)), 0, false, false, 5));
        score(u, wav(10), "k æ t").andExpect(status().isServiceUnavailable());
    }

    @Test
    void scoringIsRateLimitedPerLearner() throws Exception {
        var u = register(newEmail(), PASSWORD);
        for (int i = 0; i < 30; i++) {
            score(u, wav(10), "k æ t").andExpect(status().isOk());
        }
        score(u, wav(10), "k æ t").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.error.code").value("rate_limited"));
        score(register(newEmail(), PASSWORD), wav(10), "k æ t").andExpect(status().isOk());
    }
}
