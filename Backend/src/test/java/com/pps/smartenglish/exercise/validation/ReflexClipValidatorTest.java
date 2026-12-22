package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.ai.config.ReflexClipProperties;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** D-248: payload câu Clip phản xạ. */
class ReflexClipValidatorTest {

    private final ReflexClipValidator v = new ReflexClipValidator(new ReflexClipProperties(20, 3, 70, 10, 60, 30, 500, 3, 0.5, 0.4, 2500, 2500));
    private final ObjectMapper json = new ObjectMapper();

    private void check(String payload) throws Exception {
        v.validate(new QuestionDraft(json.readTree(payload), null, List.of(), null, List.of()), Set.of());
    }

    @Test
    void acceptsDecimalMarkAndOptionalFields() {
        assertDoesNotThrow(() -> check("{\"prompt\":\"What is your name?\",\"at\":12.3}"));
        assertDoesNotThrow(() -> check("{\"prompt\":\"Why?\",\"at\":0,\"sampleAnswer\":\"Because.\",\"hint\":\"Nêu lý do\",\"maxSeconds\":45}"));
    }

    @Test
    void rejectsMissingOrBadFields() {
        assertThrows(ApiException.class, () -> check("{\"at\":12}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\"}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":-1}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":12.34}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":\"12\"}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":1,\"maxSeconds\":5}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":1,\"sampleAnswer\":\"\"}"));
        assertThrows(ApiException.class, () -> check("{\"prompt\":\"Q\",\"at\":1,\"extra\":1}"));
    }
}
