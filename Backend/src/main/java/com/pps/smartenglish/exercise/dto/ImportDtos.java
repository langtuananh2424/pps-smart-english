package com.pps.smartenglish.exercise.dto;

import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** DTO nhập hàng loạt câu hỏi (FR-ADM-02, D-133, D-138). */
public final class ImportDtos {

    private ImportDtos() {}

    public record RowError(String field, String message, String code) {}

    /** scope: FILE (trùng dòng trước trong cùng lần nhập), BANK (cùng bộ), TOPIC (bộ khác cùng topic). */
    public record Duplicate(String scope, Long questionId, Long bankId, String bankTitle, Integer line) {}

    /**
     * question có khi đọc được dòng Excel/Dán nhanh (kể cả khi sai nội dung) để giao diện gửi lại ở bước xác nhận.
     * kind PART|GROUP|QUESTION, key, action CREATE|UPDATE|SKIP, ref (vị trí: "sheet:dòng" hoặc "questions[3]") theo gói (D-195).
     */
    public record PreviewRow(String sheet, int line, String type, String prompt, boolean valid, List<RowError> errors,
                             List<Duplicate> duplicates, CreateQuestion question, String kind, String key, String action, String ref) {}

    /** pkg có với nguồn JSON và Excel: giao diện gửi lại nguyên gói ở bước xác nhận, server kiểm lại từ đầu. */
    // mediaFiles: tên file ghi trong ô media mà chưa có id (D-252); giao diện tải lên rồi gọi xem trước lại kèm bảng id.
    public record PreviewResult(String source, int total, int valid, int invalid, List<PreviewRow> rows, List<String> warnings, List<String> warningCodes,
                                int created, int updated, int skipped, BankPackage pkg, List<String> mediaFiles) {}

    public record ConfirmRow(int line, @NotNull(message = "{required}") CreateQuestion question) {}

    /**
     * mode: ALL_OR_NOTHING (mặc định, có dòng sai thì không ghi gì) hoặc SKIP_INVALID. Gửi đúng một trong hai: rows (Dán nhanh, Excel kiểu cũ)
     * hoặc pkg (JSON, Excel); skip là danh sách ref của mục người dùng bỏ qua (chỉ dùng với pkg).
     */
    public record ConfirmImport(@NotNull(message = "{required}") @Pattern(regexp = "PASTE|EXCEL|WORD|JSON", message = "{import_source_invalid}") String source,
                                @Pattern(regexp = "ALL_OR_NOTHING|SKIP_INVALID", message = "{import_mode_invalid}")
                                String mode,
                                @Size(min = 1, max = 5000, message = "{question_size_range}") List<ConfirmRow> rows, BankPackage pkg,
                                @Size(max = 5000, message = "{items_max}") List<@Size(max = 100, message = "{text_max}") String> skip) {}

    /** ref: vị trí trong gói ("questions[3]"); Dán nhanh chỉ có line. */
    public record SkippedRow(int line, List<RowError> errors, String ref) {}

    /** imported = created + updated; unchanged: mục khớp khóa nhưng nội dung không đổi nên bỏ qua. */
    public record ImportResult(Long batchId, int imported, List<SkippedRow> skipped, int created, int updated, int unchanged) {}

    /** questionCount = số câu tạo + cập nhật; số tạo = questionCount - updatedCount. */
    public record BatchView(Long id, Long bankId, Long userId, String source, String status, int questionCount, Instant createdAt,
                            Instant undoneAt, int updatedCount) {}

    /**
     * deleted: câu chưa có lượt làm bị xóa; archived: câu đã có lượt làm bị ẩn; restored: câu được cập nhật đã khôi phục bản trước lô;
     * keptUpdated: câu được cập nhật nhưng đã có học viên làm nên giữ bản đã nhập (D-205).
     */
    public record UndoResult(Long batchId, int deleted, int archived, int restored, int keptUpdated) {}

    public record TemplateView(String type, String label, List<String> columns, List<String> notes, List<List<String>> samples,
                               boolean pasteSupported) {}
}
