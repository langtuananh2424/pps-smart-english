package com.pps.smartenglish.admin.controller;

import com.pps.smartenglish.exercise.bulk.BankExportService;
import com.pps.smartenglish.exercise.bulk.ImportGuide;
import com.pps.smartenglish.exercise.bulk.ImportProperties;
import com.pps.smartenglish.exercise.bulk.ImportService;
import com.pps.smartenglish.exercise.bulk.ImportTemplate;
import com.pps.smartenglish.exercise.bulk.ImportUndoService;
import com.pps.smartenglish.exercise.bulk.TemplateRegistry;
import com.pps.smartenglish.exercise.bulk.TemplateWord;
import com.pps.smartenglish.exercise.bulk.TemplateWorkbook;
import com.pps.smartenglish.exercise.dto.ImportDtos.BatchView;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmImport;
import com.pps.smartenglish.exercise.dto.ImportDtos.ImportResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.PreviewResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.TemplateView;
import com.pps.smartenglish.exercise.dto.ImportDtos.UndoResult;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.security.CurrentUser;
import com.pps.smartenglish.shared.web.PathId;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * FR-ADM-02, D-133, D-138, D-195: nhập hàng loạt câu hỏi (dán nhanh, Excel, JSON), hoàn tác theo lô, file mẫu, xuất bộ ra Excel và
 * hướng dẫn nhờ AI.
 * Cùng quyền cms.content như CmsQuestionController (SecurityConfig); CMS dùng chung cho mọi biên tập viên nên hoàn tác không giới hạn theo người nhập.
 */
@RestController
@RequestMapping("/api/admin/cms")
class CmsImportController {

    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType DOCX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final ImportService imports;
    private final ImportUndoService undoer;
    private final TemplateRegistry templates;
    private final TemplateWorkbook workbook;
    private final TemplateWord word;
    private final ImportGuide guide;
    private final ImportProperties props;
    private final BankExportService exporter;

    CmsImportController(ImportService imports, ImportUndoService undoer, TemplateRegistry templates, TemplateWorkbook workbook, TemplateWord word,
                        ImportGuide guide, ImportProperties props, BankExportService exporter) {
        this.imports = imports;
        this.undoer = undoer;
        this.templates = templates;
        this.workbook = workbook;
        this.word = word;
        this.guide = guide;
        this.props = props;
        this.exporter = exporter;
    }

    /**
     * Gửi đúng một trong hai: text (dán nhanh) hoặc file (.xlsx, .docx, .json). Chưa ghi gì.
     * media (JSON, tùy chọn): tên file ghi trong ô media -> id media đã tải lên thư viện (D-252).
     */
    @PostMapping("/banks/{id}/imports/preview")
    PreviewResult preview(@PathVariable String id, @RequestParam(required = false) String text,
                          @RequestParam(required = false) MultipartFile file,
                          @RequestPart(required = false) Map<String, Long> media) throws IOException {
        long bankId = bankId(id);
        if ((text == null) == (file == null)) {
            throw ApiException.invalid("text", "import_one_source");
        }
        if (text != null) {
            return imports.preview(bankId, imports.pasteSource(text), media);
        }
        if (file.getSize() > props.maxFileBytes()) { // chặn trước khi đọc vào RAM
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_file_too_large")
                    .message("import_file_too_large_kb", props.maxFileBytes() / 1024);
        }
        String name = file.getOriginalFilename();
        if (name != null && name.toLowerCase(Locale.ROOT).endsWith(".json")) {
            return imports.previewJson(bankId, file.getBytes(), media);
        }
        return imports.previewOffice(bankId, file.getBytes(), media);
    }

    @PostMapping("/banks/{id}/imports")
    @ResponseStatus(HttpStatus.CREATED)
    ImportResult confirm(@PathVariable String id, @Valid @RequestBody ConfirmImport req, Authentication auth) {
        return imports.confirm(bankId(id), CurrentUser.id(auth), req);
    }

    @GetMapping("/banks/{id}/imports")
    List<BatchView> history(@PathVariable String id) {
        return imports.history(bankId(id));
    }

    @PostMapping("/imports/{id}/undo")
    UndoResult undo(@PathVariable String id) {
        return undoer.undo(PathId.parse(id, "import_batch_not_found"));
    }

    @GetMapping("/import/templates")
    List<TemplateView> templates() {
        return templates.all().stream().map(CmsImportController::view).toList();
    }

    /** type để trống = đủ mọi dạng, mỗi dạng một sheet. */
    @GetMapping("/import/templates.xlsx")
    ResponseEntity<byte[]> templateFile(@RequestParam(required = false) String type) {
        return attachment(XLSX, type, ".xlsx", workbook.build(chosenTemplates(type)));
    }

    @GetMapping("/import/templates.docx")
    ResponseEntity<byte[]> wordTemplateFile(@RequestParam(required = false) String type) {
        return attachment(DOCX, type, ".docx", word.build(chosenTemplates(type)));
    }

    private List<ImportTemplate> chosenTemplates(String type) {
        return type == null ? templates.all()
                : List.of(templates.byType(type).orElseThrow(() -> ApiException.invalid("type", "question_type_invalid")));
    }

    private static ResponseEntity<byte[]> attachment(MediaType mediaType, String type, String extension, byte[] content) {
        String name = "mau-nhap-" + (type == null ? "tat-ca" : type.toLowerCase(Locale.ROOT)) + extension;
        return ResponseEntity.ok().contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"").body(content);
    }

    /** Xuất bộ theo đúng định dạng nhập (bulk-import-spec 9); gán khóa cho câu, Phần, Nhóm chưa có khóa nên là GET có ghi (audit EXPORT_BANK). */
    @GetMapping("/banks/{id}/export.xlsx")
    ResponseEntity<byte[]> export(@PathVariable String id) {
        var export = exporter.export(bankId(id));
        return ResponseEntity.ok().contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + export.filename() + "\"")
                .body(export.data());
    }

    @GetMapping("/import/guide")
    ResponseEntity<byte[]> guide() {
        return ResponseEntity.ok().contentType(new MediaType("text", "markdown", StandardCharsets.UTF_8))
                .body(guide.markdown().getBytes(StandardCharsets.UTF_8));
    }

    private static TemplateView view(ImportTemplate t) {
        return new TemplateView(t.type().name(), t.label(), t.columns(), t.columnNotes(), t.samples(),
                TemplateRegistry.pasteSupported(t.type()));
    }

    private static long bankId(String raw) {
        return PathId.parse(raw, "bank_not_found");
    }
}
