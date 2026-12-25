package com.pps.smartenglish.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.exercise.bulk.ImportService;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.stream.StreamSupport;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class CmsWordImportTest extends ImportPackageSupport {

    @Autowired private ImportService imports;

    @Test
    void wordAndExcelTemplatesHaveTheSamePlanAndTheWordBatchCanBeUndone() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] docx = call(get(CMS + "/import/templates.docx"), admin, null).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"mau-nhap-tat-ca.docx\""))
                .andReturn().getResponse().getContentAsByteArray();
        byte[] xlsx = call(get(CMS + "/import/templates.xlsx"), admin, null).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String imports = CMS + "/banks/" + bank + "/imports";
        JsonNode word = body(previewRaw(admin, bank, docx, "renamed.xlsx").andExpect(status().isOk()));
        JsonNode excel = body(previewRaw(admin, bank, xlsx, "renamed.docx").andExpect(status().isOk()));
        assertEquals("WORD", word.path("source").asText());
        assertEquals("EXCEL", excel.path("source").asText());
        assertEquals(0, word.path("invalid").asInt(), word::toString);
        assertEquals(0, word.path("warnings").size(), word::toString);
        assertEquals(12, StreamSupport.stream(word.path("rows").spliterator(), false)
                .filter(r -> "QUESTION".equals(r.path("kind").asText())).map(r -> r.path("type").asText()).distinct().count());
        assertTrue(word.path("rows").get(0).path("sheet").asText().contains("#1"));
        assertEquals(plan(excel), plan(word));

        JsonNode confirmed = body(call(MockMvcRequestBuilders.post(imports), admin,
                m("source", "WORD", "mode", "ALL_OR_NOTHING", "pkg", word.path("pkg"), "skip", List.of())).andExpect(status().isCreated()));
        long batch = confirmed.path("batchId").asLong();
        call(get(imports), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$[0].source").value("WORD"));
        call(MockMvcRequestBuilders.post(CMS + "/imports/" + batch + "/undo"), admin, null).andExpect(status().isOk());
        assertEquals(0, jdbc.queryForObject("select count(*) from questions where bank_id = ?", Integer.class, bank));
    }

    @Test
    void blankWordFileReturnsBadRequest() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        try (var doc = new XWPFDocument(); var bytes = new ByteArrayOutputStream()) {
            doc.write(bytes);
            previewRaw(admin, bank, bytes.toByteArray(), "empty.docx").andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("import_empty"));
        }
    }

    /** Hết chỗ đọc Word thì 429 ngay, Excel không bị ảnh hưởng; file hỏng không giữ chỗ. */
    @Test
    void fullWordReadersReturn429AndBadFilesReleaseTheirSlot() throws Exception {
        var admin = admin();
        long bank = bank(admin);
        byte[] docx = call(get(CMS + "/import/templates.docx"), admin, null).andReturn().getResponse().getContentAsByteArray();
        byte[] xlsx = call(get(CMS + "/import/templates.xlsx"), admin, null).andReturn().getResponse().getContentAsByteArray();
        for (int i = 0; i < 3; i++) {
            blankWordFileReturnsBadRequest();
        }
        Object target = AopTestUtils.getUltimateTargetObject(imports); // biến Object để không chọn nhầm getField(Class, ...)
        var slots = (Semaphore) ReflectionTestUtils.getField(target, "wordReads");
        int taken = slots.drainPermits();
        try {
            assertEquals(2, taken);
            previewRaw(admin, bank, docx, "a.docx").andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
            previewRaw(admin, bank, xlsx, "a.xlsx").andExpect(status().isOk());
        } finally {
            slots.release(taken);
        }
        previewRaw(admin, bank, docx, "a.docx").andExpect(status().isOk());
        assertEquals(2, slots.availablePermits());
    }

    private static List<JsonNode> plan(JsonNode preview) {
        return StreamSupport.stream(preview.path("rows").spliterator(), false).map(row -> {
            ObjectNode planRow = row.deepCopy();
            planRow.remove("sheet");
            return (JsonNode) planRow;
        }).toList();
    }
}
