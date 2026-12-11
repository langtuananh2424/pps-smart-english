package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-202: SPEAKING gộp nói tự do, AFTER_AUDIO (D-154 mục 4) và VIDEO_* (D-154 mục 5, D-158); không biến thể nào có answerKey. */
class SpeakingValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final SpeakingValidator v = new SpeakingValidator();

    private static JsonNode j(String s) {
        try {
            return s == null ? null : JSON.readTree(s.replace('\'', '"'));
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private void ok(String variant, String payload) {
        assertDoesNotThrow(() -> v.validate(new QuestionDraft(j(payload), null, List.of(), variant, List.of()), Set.of()));
    }

    private void bad(String variant, String payload, String key) {
        assertThrows(ApiException.class, () -> v.validate(new QuestionDraft(j(payload), j(key), List.of(), variant, List.of()), Set.of()));
    }

    @Test
    void acceptsFreeSpeaking() {
        ok(null, "{'part':1,'prompt':'Introduce yourself.'}");
        ok(null, "{'part':2,'prompt':'Describe a place.','cueCard':['Where?','Why?'],'maxSeconds':120}");
    }

    @Test
    void rejectsBadFreeSpeaking() {
        bad(null, "{'prompt':'x'}", null); // thiếu part
        bad(null, "{'part':4,'prompt':'x'}", null);
        bad(null, "{'part':1,'prompt':'x','cueCard':['a']}", null); // cueCard chỉ part 2
        bad(null, "{'part':1,'prompt':'x','at':3}", null); // at chỉ có ở VIDEO_*
        bad(null, "{'part':1,'prompt':'x'}", "{'a':1}");
        bad("NOPE", "{'part':1,'prompt':'x'}", null); // biến thể lạ
    }

    @Test
    void acceptsAfterAudioWithOptionalSeconds() {
        ok("AFTER_AUDIO", "{'prompt':'Repeat what you heard.'}");
        ok("AFTER_AUDIO", "{'prompt':'Repeat.','maxSeconds':90}");
    }

    @Test
    void rejectsBadAfterAudio() {
        bad("AFTER_AUDIO", null, null);
        bad("AFTER_AUDIO", "{}", null); // thiếu prompt
        bad("AFTER_AUDIO", "{'prompt':''}", null);
        bad("AFTER_AUDIO", "{'prompt':'x','maxSeconds':5}", null);
        bad("AFTER_AUDIO", "{'prompt':'x','maxSeconds':181}", null);
        bad("AFTER_AUDIO", "{'prompt':'x','part':1}", null); // part chỉ có ở nói tự do
        bad("AFTER_AUDIO", "{'prompt':'x','at':3}", null);
        bad("AFTER_AUDIO", "{'prompt':'x'}", "{'a':1}");
    }

    @Test
    void acceptsEachVideoVariant() {
        ok("VIDEO_SHORT", "{'at':45,'prompt':'What did you do after school?'}");
        ok("VIDEO_SHORT", "{'at':0,'prompt':'x','maxSeconds':45}");
        ok("VIDEO_CUE", "{'at':30,'prompt':'Describe a place.','cue':'Where is it? Why do you like it?'}");
        ok("VIDEO_DISCUSS", "{'at':30,'prompt':'Which do you prefer?','instruction':'Nêu lựa chọn và giải thích.','maxSeconds':90}");
        ok("VIDEO_PICTURE", "{'at':12,'prompt':'Describe the picture.'}");
    }

    @Test
    void rejectsBadVideoPayload() {
        bad("VIDEO_SHORT", null, null);
        bad("VIDEO_SHORT", "{'prompt':'x'}", null); // thiếu at
        bad("VIDEO_SHORT", "{'at':-1,'prompt':'x'}", null);
        bad("VIDEO_SHORT", "{'at':'1:30','prompt':'x'}", null); // at là số giây
        bad("VIDEO_SHORT", "{'at':5}", null); // thiếu prompt
        bad("VIDEO_SHORT", "{'at':5,'prompt':''}", null);
        bad("VIDEO_SHORT", "{'at':5,'prompt':'x','maxSeconds':9}", null);
        bad("VIDEO_SHORT", "{'at':5,'prompt':'x','maxSeconds':181}", null);
        bad("VIDEO_SHORT", "{'at':5,'prompt':'x','cue':'y'}", null); // cue chỉ có ở VIDEO_CUE
        bad("VIDEO_SHORT", "{'part':1,'at':5,'prompt':'x'}", null);
        bad("VIDEO_CUE", "{'at':5,'prompt':'x'}", null); // thiếu cue
        bad("VIDEO_DISCUSS", "{'at':5,'prompt':'x'}", null); // thiếu instruction
        bad("VIDEO_DISCUSS", "{'at':5,'prompt':'x','cue':'y'}", null);
        bad("VIDEO_PICTURE", "{'at':5,'prompt':'x','image':'a.png'}", null); // ảnh là media của câu, không nằm trong payload
        bad("VIDEO_SHORT", "{'at':5,'prompt':'x'}", "{'a':1}");
    }
}
