package com.pps.smartenglish.exercise.bulk;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.shared.error.ApiException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OpcPrecheckTest {

    private static final ImportProperties PROPS = new ImportProperties(2_097_152, 500, 200_000, 20_971_520, 0.01, 2_000, 200, 4_194_304);
    private static final String CORE = "application/vnd.openxmlformats-package.core-properties+xml";

    @ParameterizedTest
    @ValueSource(strings = {
        "<Default Extension=\"PSMDCP\" ContentType=\"" + CORE + "\"/>",
        "<Override PartName=\"/meta/Info.psmdcp\" ContentType=\"" + CORE + "\"/>"})
    void limitsCorePropertiesOfWorkbooksHoweverTheyAreDeclared(String declaration) throws Exception {
        assertDoesNotThrow(() -> read(workbook(declaration, "meta/info.psmdcp", 60_000)));
        var error = assertThrows(ApiException.class, () -> read(workbook(declaration, "meta/info.psmdcp", 70_000)));
        assertEquals("import_file_invalid", error.getCode());
    }

    @Test
    void ignoresEntriesThatAreNotPackageParts() throws Exception {
        assertDoesNotThrow(() -> read(workbook("", "[trash]/0000.dat", 70_000)));
    }

    @Test
    void limitsTheTotalInflatedSize() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (int i = 0; i < 5; i++) {
                zip.putNextEntry(new ZipEntry("xl/" + i + ".xml"));
                zip.write(new byte[10_000_000]);
                zip.closeEntry();
            }
        }
        assertTrue(out.size() < PROPS.maxFileBytes());
        assertThrows(ApiException.class, () -> OpcPrecheck.check(out.toByteArray(), PROPS));
    }

    private static void read(byte[] file) throws Exception {
        OpcPrecheck.check(file, PROPS);
    }

    private static byte[] workbook(String declaration, String extra, int size) throws Exception {
        var out = new ByteArrayOutputStream();
        var source = new TemplateWorkbook().build(List.of());
        try (var in = new ZipArchiveInputStream(new ByteArrayInputStream(source)); var zip = new ZipOutputStream(out)) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                if ("[Content_Types].xml".equals(e.getName())) {
                    text = text.replace("</Types>", declaration + "</Types>");
                    assertTrue(text.contains(declaration));
                }
                zip.putNextEntry(new ZipEntry(e.getName()));
                zip.write(text.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry(extra));
            var body = new StringBuilder();
            while (body.length() < size) {
                body.append(UUID.randomUUID());
            }
            zip.write(body.substring(0, size).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
