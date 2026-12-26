package com.pps.smartenglish.shared.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** NFR-SEC-01: test khác chạy bcrypt mức thấp cho nhanh, nên mức 12 của bản chạy thật phải được giữ ở đây. */
class PasswordStrengthTest {

    @Test
    void productionDefaultIsTwelveAndNoAppConfigLowersIt() throws Exception {
        var method = SecurityConfig.class.getDeclaredMethod("passwordEncoder", int.class);
        assertEquals("${app.security.bcrypt-strength:12}", method.getParameters()[0].getAnnotation(Value.class).value());
        assertTrue(new SecurityConfig().passwordEncoder(12).encode("x").startsWith("$2a$12$"));
        try (var files = Files.list(Path.of("src/main/resources"))) {
            for (Path f : files.filter(p -> p.getFileName().toString().startsWith("application")).toList()) {
                assertFalse(Files.readString(f).contains("bcrypt-strength"), f.toString());
            }
        }
    }
}
