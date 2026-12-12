package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmImport;
import com.pps.smartenglish.exercise.dto.ImportDtos.ImportResult;
import com.pps.smartenglish.shared.error.ApiException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;

/** Trần thân bước xác nhận khi không có Content-Length (chunked), và converter không đụng tới kiểu hay mapper khác. */
class ConfirmBodyConverterTest {

    private static final ImportProperties PROPS = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2000, 200, 1000);

    private static MockHttpInputMessage body(String json) {
        var msg = new MockHttpInputMessage(json.getBytes(StandardCharsets.UTF_8));
        msg.getHeaders().setContentType(MediaType.APPLICATION_JSON); // không đặt Content-Length: giống thân chunked
        return msg;
    }

    @Test
    void bodyWithoutLengthIsCutOffOnceItPassesTheCap() {
        var converter = new ConfirmBodyConverter(new ObjectMapper(), PROPS);
        String big = "{\"source\":\"JSON\",\"skip\":[\"" + "a".repeat(2000) + "\"]}";
        var e = assertThrows(ApiException.class, () -> converter.read(ConfirmImport.class, null, body(big)));
        assertEquals("import_too_large", e.getCode());
        var ok = (ConfirmImport) assertDoesNotThrow(() -> converter.read(ConfirmImport.class, null, body("{\"source\":\"JSON\"}")));
        assertEquals("JSON", ok.source());
    }

    @Test
    void onlyReadsConfirmBodiesAndLeavesTheSharedMapperAlone() throws Exception {
        var shared = new ObjectMapper();
        var converter = new ConfirmBodyConverter(shared, PROPS);
        assertTrue(converter.canRead(ConfirmImport.class, MediaType.APPLICATION_JSON));
        assertFalse(converter.canRead(ImportResult.class, MediaType.APPLICATION_JSON));
        assertFalse(converter.canRead(Object.class, MediaType.APPLICATION_JSON));
        assertFalse(converter.canWrite(ConfirmImport.class, MediaType.APPLICATION_JSON));
        // mapper chung vẫn đọc được tài liệu lồng 100 tầng: trần 41 chỉ nằm trên bản sao
        assertDoesNotThrow(() -> shared.readTree("[".repeat(100) + "]".repeat(100)));
    }
}
