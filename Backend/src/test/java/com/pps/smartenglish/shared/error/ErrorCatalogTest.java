package com.pps.smartenglish.shared.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Kiểm file dịch và code nguồn khớp nhau; không cần Spring. */
class ErrorCatalogTest {

    /** Module đã chuyển hết câu lỗi sang mã; thêm dần khi chuyển tiếp. */
    private static final List<String> CONVERTED = List.of("shared", "auth", "profile", "provision",
            "exercise", "placement", "pronunciation",
            "catalog", "lessoncontent", "media", "lms", "ai", "suggestion",
            "classroom", "commerce", "support", "retention", "home", "admin");

    /** Tiếng Việt là dữ liệu, không phải lỗi: thư gửi người dùng, file Excel mẫu, nội dung Q&A mặc định. */
    private static final Set<String> DATA_FILES = Set.of("MailTemplate.java", "StudentSheetTemplate.java", "TemplateWord.java", "QaDefaults.java",
            // ai: prompt gửi mô hình và nhận xét, nhãn hiển thị cho học viên; lỗi trong các file này đã là mã hoặc tiếng Anh
            "PromptBuilder.java", "FakeAiGradingProvider.java", "IeltsSpeakingStrategy.java", "ReflexSpeakingStrategy.java",
            "ReflexScoring.java", "ReflexClipSpeakGradeHandler.java", "ReflexSetGradeHandler.java", "ReflexWritingGrader.java",
            "ReflexClipWriteGradeHandler.java", "AiQuotaHistoryService.java", "AttemptAiScores.java", "AiJobService.java",
            // câu của Cam, thông báo gửi học viên, nhãn nhóm thông báo, nội dung lời nhắc, tiêu đề CSV
            "CamTexts.java", "NotificationService.java", "NotificationGroup.java", "SessionReminderService.java",
            "TeachingReportService.java", "AdminOrderService.java",
            // tên cột, hướng dẫn, dòng ví dụ và cú pháp dán nhanh của file nhập/xuất câu hỏi
            "BaseTemplate.java", "ChoiceTemplates.java", "LanguageTemplates.java", "NewTypeTemplates.java", "ExcelColumns.java",
            "TemplateWorkbook.java", "BankExportService.java", "ImportGuide.java", "PasteSource.java",
            // nhãn hiển thị của dạng, biến thể, thẻ câu hỏi (là dữ liệu trả cho giao diện, không phải lỗi)
            "GapFillVariant.java", "QuestionFamily.java", "QuestionType.java", "SpeakingVariant.java", "TopicTag.java", "TrueFalseVariant.java");
    private static final Set<String> DATA_LITERALS = Set.of(
            "Tên đăng nhập", "Họ và tên", "Ngày sinh", // tiêu đề cột Excel
            "Học viên tự xóa tài khoản", // lý do ghi nhật ký
            "Quản trị viên", // tên hiển thị của admin đầu tiên
            "Kiểm tra cuối khóa", "Luyện thêm", // tiêu đề bài trả về cho học viên, không phải lỗi
            // nhận xét chấm câu viết lại, lưu vào bài làm (RewriteRules)
            "Câu trả lời quá dài.", "Bạn chưa viết câu trả lời.", "Câu chưa dùng từ nối bắt buộc: ", "Chính xác.",
            " (bản sao)", // hậu tố tên phần được nhân bản (dữ liệu)
            "bạn", "Bài viết", "Học viên ẩn danh"); // nội dung hiển thị, không phải lỗi

    private static final Path MAIN = Path.of("src/main/java/com/pps/smartenglish");
    private static final Path CATALOG = Path.of("src/main/resources/i18n/errors");
    private static final Pattern VIETNAMESE = Pattern.compile("(?iu)[àáảãạăằắẳẵặâầấẩẫậđèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ]");
    private static final Pattern STRING = Pattern.compile("\"((?:[^\"\\\\\n]++|\\\\.)*+)\"");
    private static final Pattern COMMENT_OR_STRING = Pattern.compile("(\"(?:[^\"\\\\\n]++|\\\\.)*+\"|'(?:[^'\\\\]|\\\\.)++')|//[^\n]*+|(?s:/\\*.*?\\*/)");
    private static final String CODE = "\"([a-z0-9_]+)\"";
    private static final List<Pattern> CODE_USES = List.of(
            // of() có message() nối ngay sau thì câu lấy từ mã của message()
            Pattern.compile("ApiException\\s*\\.of\\(\\s*[\\w.]+,\\s*" + CODE + "(?!\\)\\s*\\.message\\()"),
            Pattern.compile("ApiException\\s*\\.invalid\\(\\s*[^,]+,\\s*" + CODE),
            Pattern.compile("\\.field\\(\\s*[^,()]+,\\s*" + CODE),
            Pattern.compile("\\.message\\(\\s*" + CODE),
            Pattern.compile("\\bMsg\\.of\\(\\s*" + CODE),
            Pattern.compile("PathId\\.parse\\(\\s*\\w+,\\s*" + CODE + "\\s*\\)"),
            Pattern.compile("\\btaken\\(\\s*\"\\w+\",\\s*" + CODE),
            Pattern.compile("\"\\{([a-z0-9_]+)}\""));
    private static final Pattern CONSTRAINT = Pattern.compile("@(NotNull|NotBlank|NotEmpty|Size|Min|Max|DecimalMin|DecimalMax|Pattern|Email"
            + "|Positive|PositiveOrZero|Negative|Digits|Future|FutureOrPresent|Past|PastOrPresent|AssertTrue|AssertFalse)\\b(\\([^()]*\\))?");

    @Test
    void bothLanguagesHaveTheSameKeysAndArgumentsAndNoCodeIsDefinedTwice() {
        Map<String, String> owner = new HashMap<>();
        for (Path en : files(CATALOG, ".properties")) {
            String name = en.getFileName().toString();
            if (name.endsWith("_vi.properties")) {
                assertThat(en.resolveSibling(name.replace("_vi.", "."))).exists();
                continue;
            }
            Properties english = load(en);
            Properties vietnamese = load(en.resolveSibling(name.replace(".properties", "_vi.properties")));
            assertThat(vietnamese.stringPropertyNames()).as(name).containsExactlyInAnyOrderElementsOf(english.stringPropertyNames());
            for (String key : english.stringPropertyNames()) {
                assertThat(owner.put(key, name)).as("trùng mã %s trong %s", key, name).isNull();
                assertThat(arguments(english.getProperty(key))).as(key).isEqualTo(arguments(vietnamese.getProperty(key)));
                assertThat(VIETNAMESE.matcher(english.getProperty(key)).find()).as("tiếng Anh còn dấu: %s", key).isFalse();
            }
            // Properties lặng lẽ giữ dòng sau nên đếm riêng để bắt khóa trùng trong cùng một file
            assertThat(read(en).lines().filter(l -> l.contains("=")).count()).as(name).isEqualTo(english.size());
        }
    }

    @Test
    void everyCodeUsedInSourceHasAMessage() {
        Set<String> known = new TreeSet<>();
        files(CATALOG, ".properties").forEach(f -> known.addAll(load(f).stringPropertyNames()));
        List<String> missing = new ArrayList<>();
        for (Path file : files(MAIN, ".java")) {
            String source = stripComments(read(file));
            for (Pattern use : CODE_USES) {
                use.matcher(source).results().filter(m -> !known.contains(m.group(1)))
                        .forEach(m -> missing.add(file.getFileName() + ": " + m.group(1)));
            }
            // annotation mặc định của Jakarta được dịch theo mã field_<tên>
            CONSTRAINT.matcher(STRING.matcher(source).replaceAll("\"\"")).results()
                    .map(m -> "field_" + m.group(1).replaceAll("(?<=[a-z])(?=[A-Z])", "_").toLowerCase(Locale.ROOT))
                    .filter(c -> !known.contains(c)).forEach(c -> missing.add(file.getFileName() + ": " + c));
        }
        assertThat(missing).isEmpty();
    }

    @Test
    void convertedModulesHaveNoVietnameseTextAndNoUnmessagedConstraint() {
        List<String> found = new ArrayList<>();
        for (String module : CONVERTED) {
            for (Path file : files(MAIN.resolve(module), ".java")) {
                String source = stripComments(read(file));
                if (!DATA_FILES.contains(file.getFileName().toString())) {
                    STRING.matcher(source).results().map(m -> m.group(1))
                            .filter(s -> VIETNAMESE.matcher(s).find() && !DATA_LITERALS.contains(s))
                            .forEach(s -> found.add(file.getFileName() + ": " + s));
                }
                CONSTRAINT.matcher(STRING.matcher(source).replaceAll("\"\"")).results()
                        .filter(m -> m.group(2) == null || !m.group(2).contains("message"))
                        .forEach(m -> found.add(file.getFileName() + ": thiếu message ở " + m.group()));
            }
        }
        assertThat(found).isEmpty();
    }

    private static String stripComments(String source) {
        return COMMENT_OR_STRING.matcher(source).replaceAll(m -> m.group(1) == null ? "" : java.util.regex.Matcher.quoteReplacement(m.group(1)));
    }

    /** Kiểm cú pháp MessageFormat (dấu ' phải viết '') rồi trả tập tham số. */
    private static Set<String> arguments(String pattern) {
        new MessageFormat(pattern);
        assertThat(pattern.replaceAll("'[{}]'|''", "")).as("dấu nháy đơn lẻ").doesNotContain("'");
        Set<String> args = new TreeSet<>();
        Pattern.compile("\\{'?}?([a-z0-9]+)").matcher(pattern).results().forEach(m -> args.add(m.group(1)));
        return args;
    }

    private static List<Path> files(Path root, String suffix) {
        try (var walk = Files.walk(root)) {
            return walk.filter(f -> f.toString().endsWith(suffix)).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Properties load(Path file) {
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(reader);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return p;
    }
}
