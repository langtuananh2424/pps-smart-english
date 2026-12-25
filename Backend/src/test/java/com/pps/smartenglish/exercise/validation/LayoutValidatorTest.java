package com.pps.smartenglish.exercise.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.config.LayoutProperties;
import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** D-261: đoạn ngắn CARD và phiếu nhiều ô trên một dòng. */
class LayoutValidatorTest {

    private final ObjectMapper json = new ObjectMapper();
    private final LayoutValidator validator = new LayoutValidator(richText(), new LayoutProperties(50, 10, 30, 30, 100_000));

    private static RichText richText() {
        var ctor = RichText.class.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        try {
            return (RichText) ctor.newInstance(mock(MediaService.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode layout(String s) {
        try {
            return json.readTree(s);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void cardKeepsStyleAndCleanHtmlWithoutSlots() {
        var out = validator.validate(layout("{\"kind\":\"CARD\",\"title\":\"Sale\",\"style\":\"AD\","
                + "\"html\":\"<p onclick=\\\"x()\\\">Half price {q1}<script>bad()</script></p>\"}"));
        assertEquals("AD", out.get("style").asText());
        assertEquals("<p>Half price {q1}</p>", out.get("html").asText());
        assertEquals(List.of(), LayoutIndex.of(out).slots());
        assertFalse(out.has("slot"));
    }

    @Test
    void cardRejectsMissingOrUnknownStyleAndExtraFields() {
        assertThrows(ApiException.class, () -> validator.validate(layout("{\"kind\":\"CARD\",\"html\":\"<p>a</p>\"}")));
        assertThrows(ApiException.class, () -> validator.validate(layout("{\"kind\":\"CARD\",\"style\":\"NEON\",\"html\":\"<p>a</p>\"}")));
        assertThrows(ApiException.class, () -> validator.validate(layout("{\"kind\":\"CARD\",\"style\":\"AD\",\"html\":\"<p>a</p>\",\"rows\":[]}")));
    }

    @Test
    void formValueHoldsSlots() {
        var out = validator.validate(layout("{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Name\",\"slot\":\"q1\"},"
                + "{\"label\":\"Area\",\"value\":\"close to {q2} and {q3}\"}]}"));
        assertEquals(List.of("q1", "q2", "q3"), LayoutIndex.of(out).slots());
        validator.validate(layout("{\"kind\":\"FORM\",\"rows\":[{\"label\":\"Area\",\"value\":\"near {q1}\"}]}"));
    }

    @Test
    void formRejectsRepeatedSlotAndSlotWithValue() {
        for (String rows : List.of("[{\"label\":\"a\",\"slot\":\"q1\"},{\"label\":\"b\",\"value\":\"{q1}\"}]",
                "[{\"label\":\"a\",\"value\":\"{q1} {q1}\"}]", "[{\"label\":\"a\",\"slot\":\"q1\",\"value\":\"x\"}]")) {
            assertThrows(ApiException.class, () -> validator.validate(layout("{\"kind\":\"FORM\",\"rows\":" + rows + "}")));
        }
    }
}
