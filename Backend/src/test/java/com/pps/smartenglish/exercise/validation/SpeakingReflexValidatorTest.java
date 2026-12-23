package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.SpeakingReflexProperties;
import com.pps.smartenglish.exercise.listening.AudioMediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-183, D-197: payload {prompt ≤ 300, audioAssetId?, maxSeconds? 15..30}, không có answerKey. */
class SpeakingReflexValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final AudioMediaService audio = mock(AudioMediaService.class);
    private final SpeakingReflexValidator v = new SpeakingReflexValidator(audio,
            new SpeakingReflexProperties(5, 10, 15, 30, 30, 3, 2000, 4000, 1.0, Duration.ofSeconds(3), Duration.ofMinutes(15), 1500));

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void ok(String payload, String key) {
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(payload), j(key), List.of()), Set.of()));
    }

    private void bad(String payload, String key) {
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(payload), j(key), List.of()), Set.of()));
    }

    @Test
    void acceptsPromptOnlyOrWithSecondsAndAudio() {
        ok("{'prompt':'What is your name?'}", null);
        ok("{'prompt':'What is your name?','maxSeconds':15}", null);
        ok("{'prompt':'What is your name?','maxSeconds':30,'audioAssetId':7}", null);
        verify(audio).requireAudio(7L);
    }

    @Test
    void rejectsBadPayload() {
        bad(null, null);
        bad("{}", null); // thiếu prompt
        bad("{'prompt':''}", null);
        bad("{'prompt':'" + "x".repeat(301) + "'}", null); // quá 300 ký tự
        bad("{'prompt':'x','maxSeconds':14}", null);
        bad("{'prompt':'x','maxSeconds':31}", null);
        bad("{'prompt':'x','maxSeconds':'30'}", null);
        bad("{'prompt':'x','audioAssetId':0}", null);
        bad("{'prompt':'x','part':1}", null); // trường lạ
        bad("{'prompt':'x'}", "{'a':1}"); // có answerKey
    }

    @Test
    void acceptsExactly300Characters() {
        ok("{'prompt':'" + "x".repeat(300) + "'}", null);
    }

    @Test
    void audioThatIsNotReadyIsRejected() {
        when(audio.requireAudio(anyLong())).thenThrow(ApiException.invalid("audio", "listening_audio_not_ready"));
        bad("{'prompt':'x','audioAssetId':9}", null);
    }
}
