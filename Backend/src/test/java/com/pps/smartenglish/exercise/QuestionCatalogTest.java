package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.exercise.bulk.ImportTemplate;
import com.pps.smartenglish.exercise.bulk.TemplateRegistry;
import com.pps.smartenglish.exercise.domain.QuestionCatalog;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.grading.QuestionGrader;
import com.pps.smartenglish.pronunciation.config.PronunciationProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;
import org.springframework.core.type.filter.AssignableTypeFilter;

/**
 * D-193: tệp danh mục dạng câu của web phải khớp enum. Lệch thì fail; sinh lại bằng
 * {@code mvn test -Dtest=QuestionCatalogTest -Dregen=true} (chạy từ thư mục Backend).
 */
class QuestionCatalogTest {

    private static final Path FILE = Path.of("../Web/src/features/exercises/questionTypes.generated.json");

    private static String expected() {
        // Context nhẹ: chỉ grader và template, không dựng cả ứng dụng.
        try (var ctx = new AnnotationConfigApplicationContext()) {
            var scan = new ClassPathBeanDefinitionScanner(ctx, false);
            scan.addIncludeFilter(new AssignableTypeFilter(QuestionGrader.class));
            scan.addIncludeFilter(new AssignableTypeFilter(ImportTemplate.class));
            scan.addIncludeFilter(new AssignableTypeFilter(GraderRegistry.class));
            scan.addIncludeFilter(new AssignableTypeFilter(TemplateRegistry.class));
            scan.scan("com.pps.smartenglish.exercise.grading", "com.pps.smartenglish.exercise.bulk");
            // PronounceWordGrader đọc ngưỡng đạt từ cấu hình phát âm (D-240); giá trị không ảnh hưởng danh mục.
            ctx.registerBean(PronunciationProperties.class, () -> new PronunciationProperties(1, 30, 80));
            ctx.refresh();
            var graders = ctx.getBean(GraderRegistry.class);
            var templates = ctx.getBean(TemplateRegistry.class);
            var withTemplate = templates.all().stream().map(ImportTemplate::type).collect(Collectors.toSet());
            return QuestionCatalog.json(graders::isAutoGraded, withTemplate::contains, TemplateRegistry::pasteSupported);
        }
    }

    @Test
    void generatedFileMatchesEnum() throws IOException {
        String expected = expected();
        if (Boolean.getBoolean("regen")) {
            Files.writeString(FILE, expected, StandardCharsets.UTF_8);
        }
        assertTrue(Files.exists(FILE), "Thiếu " + FILE + "; sinh bằng: mvn test -Dtest=QuestionCatalogTest -Dregen=true");
        String actual = Files.readString(FILE, StandardCharsets.UTF_8).replace("\r\n", "\n");
        assertEquals(expected, actual, "questionTypes.generated.json lệch QuestionType; sinh lại: mvn test -Dtest=QuestionCatalogTest -Dregen=true");
    }

    @Test
    void everyTypeHasLabelFamilyAndUniqueLabel() {
        Arrays.stream(QuestionType.values()).forEach(t -> {
            assertNotNull(t.family(), t.name());
            assertTrue(!t.label().isBlank(), t.name());
            assertEquals(t.name().startsWith("IELTS_"), t.ieltsName() != null, t.name());
        });
        assertEquals(QuestionType.values().length, Arrays.stream(QuestionType.values()).map(QuestionType::label).distinct().count());
    }
}
