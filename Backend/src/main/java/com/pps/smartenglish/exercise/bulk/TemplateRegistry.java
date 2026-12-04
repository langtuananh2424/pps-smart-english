package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.domain.QuestionType;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.poi.ss.util.WorkbookUtil;
import org.springframework.stereotype.Component;

/** Chọn template theo tên sheet/tiêu đề hoặc theo dạng (cùng kiểu GraderRegistry); thứ tự theo bean để file mẫu ổn định. */
@Component
public class TemplateRegistry {

    private final List<ImportTemplate> all;
    private final Map<String, ImportTemplate> byLabel = new LinkedHashMap<>();

    TemplateRegistry(List<ImportTemplate> all) {
        this.all = all.stream().sorted(java.util.Comparator.comparing(t -> t.type().ordinal())).toList();
        this.all.forEach(t -> {
            byLabel.put(RowCells.key(t.label()), t);
            byLabel.put(RowCells.key(sheetName(t)), t); // tên sheet đã bỏ ký tự cấm
        });
    }

    public List<ImportTemplate> all() {
        return all;
    }

    /** Kết quả tra tên: legacy = khớp bảng tên cũ, bên gọi nên cảnh báo cho người nhập kiểm tra. */
    public record Resolved(ImportTemplate template, boolean legacy) {}

    /** Khớp theo nhãn chuẩn, rồi tên enum (CONNECTIVE_MCQ...), rồi bảng tên cũ. */
    public Optional<Resolved> resolve(String name) {
        String k = RowCells.key(name);
        ImportTemplate t = byLabel.get(k);
        if (t == null) {
            t = all.stream().filter(x -> RowCells.key(x.type().name()).equals(k)).findFirst().orElse(null);
        }
        if (t != null) {
            return Optional.of(new Resolved(t, false));
        }
        return LegacySheetNames.find(name).flatMap(this::templateOf).map(x -> new Resolved(x, true));
    }

    Optional<ImportTemplate> templateOf(QuestionType type) {
        return all.stream().filter(t -> t.type() == type).findFirst();
    }

    /** Tên sheet Excel: "/" (Excel cấm) đổi thành "-" cho dễ đọc, rồi bỏ ký tự cấm khác và cắt 31 ký tự. */
    public static String sheetName(ImportTemplate t) {
        return WorkbookUtil.createSafeSheetName(t.label().replace(" / ", " - ").replace("/", "-"));
    }

    /** Nhãn chuẩn của các dạng dán nhanh được, cho thông báo "dùng: ...". */
    public static String pasteLabels() {
        return Arrays.stream(QuestionType.values()).filter(TemplateRegistry::pasteSupported).map(QuestionType::label)
                .collect(Collectors.joining(", "));
    }

    public Optional<ImportTemplate> byType(String type) {
        return all.stream().filter(t -> t.type().name().equals(type)).findFirst();
    }

    /** Các dạng dán nhanh hỗ trợ (spec 5.2). */
    public static boolean pasteSupported(QuestionType type) {
        return type == QuestionType.CONNECTIVE_MCQ || type == QuestionType.MCQ || type == QuestionType.CONNECTIVE_MATCH
                || type == QuestionType.CONNECTIVE_CLOZE || type == QuestionType.GRAMMAR_BUILD;
    }
}
