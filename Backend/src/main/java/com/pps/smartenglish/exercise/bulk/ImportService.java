package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.DuplicateFinder.Candidate;
import com.pps.smartenglish.exercise.bulk.ImportSource.SourceRow;
import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.content.PromptHash;
import com.pps.smartenglish.exercise.domain.ImportBatch;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.ChoiceItem;
import com.pps.smartenglish.exercise.dto.BankPackage.Origin;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import com.pps.smartenglish.exercise.dto.ImportDtos.BatchView;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmImport;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmRow;
import com.pps.smartenglish.exercise.dto.ImportDtos.Duplicate;
import com.pps.smartenglish.exercise.dto.ImportDtos.ImportResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.PreviewResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.PreviewRow;
import com.pps.smartenglish.exercise.dto.ImportDtos.SkippedRow;
import com.pps.smartenglish.exercise.repository.ImportBatchRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.service.CmsQuestionService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nhập hàng loạt câu hỏi (FR-ADM-02, D-133, D-195): mọi nguồn (dán nhanh, Excel, JSON) thành một gói chuẩn rồi xem trước (không ghi gì)
 * và xác nhận một lô. Xác nhận nhận lại câu (Excel/Dán nhanh) hoặc cả gói (JSON) và kiểm lại từ đầu bằng cùng bộ luật như xem trước.
 */
@Service
public class ImportService {

    private static final int ERROR_DETAILS_MAX = 20;

    private final QuestionBankRepository banks;
    private final ImportBatchRepository batches;
    private final CmsQuestionService cms;
    private final PackagePlanner planner;
    private final PackageWriter writer;
    private final PackageJson packageJson;
    private final DuplicateFinder duplicates;
    private final TemplateRegistry templates;
    private final ImportProperties props;
    private final AuditRecorder audit;
    private final Clock clock;

    ImportService(QuestionBankRepository banks, ImportBatchRepository batches, CmsQuestionService cms,
                  PackagePlanner planner, PackageWriter writer, PackageJson packageJson, DuplicateFinder duplicates,
                  TemplateRegistry templates, ImportProperties props, AuditRecorder audit, Clock clock) {
        this.banks = banks;
        this.batches = batches;
        this.cms = cms;
        this.planner = planner;
        this.writer = writer;
        this.packageJson = packageJson;
        this.duplicates = duplicates;
        this.templates = templates;
        this.props = props;
        this.audit = audit;
        this.clock = clock;
    }

    public ImportSource pasteSource(String text) {
        return new PasteSource(text, templates, props);
    }

    public ImportSource excelSource(byte[] data) {
        return new ExcelSource(data, templates, props);
    }

    /** Không ghi gì vào CSDL (kể cả dấu vân tay của câu cũ, xem DuplicateFinder). */
    @Transactional(readOnly = true)
    public PreviewResult preview(long bankId, ImportSource source) {
        QuestionBank bank = importableBank(bankId);
        var parsed = source.read();
        if (parsed.rows().isEmpty()) {
            // Mọi sheet bị bỏ qua thường là file theo mẫu cũ: nói rõ để người soạn tải mẫu mới.
            String msg = parsed.warnings().isEmpty() ? "Không có câu hỏi nào để nhập"
                    : "Không có câu hỏi nào để nhập. File không theo mẫu hiện hành, hãy tải file mẫu mới. "
                            + String.join("; ", parsed.warnings().subList(0, Math.min(5, parsed.warnings().size())));
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_empty", msg);
        }
        return preview(bank, source.name(), BankPackage.ofQuestions(items(parsed.rows())), false, Set.of(), parsed.warnings());
    }

    /** File JSON theo gói pps-bank/1; khóa bắt buộc. Trả lại cả gói để giao diện gửi lại khi xác nhận. */
    @Transactional(readOnly = true)
    public PreviewResult previewJson(long bankId, byte[] data) {
        QuestionBank bank = importableBank(bankId);
        return preview(bank, "JSON", packageJson.read(data), true, Set.of(), List.of());
    }

    private PreviewResult preview(QuestionBank bank, String source, BankPackage pkg, boolean json, Set<String> skip, List<String> warnings) {
        Plan plan = planner.plan(bank, pkg, skip, json, cms.grammarElements());
        List<Entry> entries = plan.entries();
        Map<Integer, List<Duplicate>> dups = duplicates.find(bank, candidates(plan, entries));
        List<PreviewRow> rows = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            rows.add(new PreviewRow(e.sheet, e.line, e.type, e.summary, e.valid(), List.copyOf(e.errors), dups.getOrDefault(i, List.of()),
                    json ? null : e.request, e.kind.name(), e.key, e.action.name(), e.ref));
        }
        int valid = (int) entries.stream().filter(Entry::valid).count();
        return new PreviewResult(source, rows.size(), valid, rows.size() - valid, rows, warnings, count(plan, Action.CREATE),
                count(plan, Action.UPDATE), count(plan, Action.SKIP), json ? pkg : null);
    }

    /** Chỉ câu sắp được tạo mới cần so trùng; câu cập nhật sẽ trùng chính nó. index = vị trí dòng trong danh sách xem trước. */
    private static List<Candidate> candidates(Plan plan, List<Entry> entries) {
        List<Candidate> out = new ArrayList<>();
        for (var w : plan.questions) {
            if (w.prepared != null && w.entry.valid() && w.entry.action == Action.CREATE) {
                out.add(new Candidate(entries.indexOf(w.entry), w.entry.line,
                        PromptHash.of(w.prepared.prompt(), w.prepared.draft().payload())));
            }
        }
        return out;
    }

    private static int count(Plan plan, Action a) {
        return (int) plan.entries().stream().filter(e -> e.valid() && e.action == a).count();
    }

    /** Một lô: tất cả mục đã kiểm cùng được ghi hoặc không mục nào (một transaction). */
    @Transactional
    public ImportResult confirm(long bankId, long userId, ConfirmImport req) {
        if (banks.lockById(bankId).isEmpty()) { // tuần tự hóa các lần nhập vào cùng một bộ để thứ tự câu không đè nhau
            throw new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi");
        }
        QuestionBank bank = importableBank(bankId);
        boolean json = "JSON".equals(req.source());
        if (json ? req.pkg() == null || req.rows() != null : req.rows() == null || req.pkg() != null) {
            throw ApiException.validation(json ? "pkg" : "rows", json ? "Nguồn JSON cần gửi gói (pkg), không gửi rows"
                    : "Nguồn Excel/Dán nhanh cần gửi rows, không gửi pkg");
        }
        if (!json && req.rows().size() > props.maxRows()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_too_many_rows", "Tối đa " + props.maxRows() + " câu mỗi lần nhập");
        }
        BankPackage pkg = json ? req.pkg() : BankPackage.ofQuestions(rowItems(req.rows()));
        Set<String> skip = req.skip() == null ? Set.of() : new HashSet<>(req.skip());
        Plan plan = planner.plan(bank, pkg, skip, json, cms.grammarElements());
        List<SkippedRow> skipped = plan.entries().stream().filter(e -> !e.valid()).map(e -> new SkippedRow(e.line, e.errors, e.ref)).toList();
        if (!skipped.isEmpty() && !"SKIP_INVALID".equals(req.mode())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_has_errors",
                    "Có " + skipped.size() + " dòng lỗi, chưa nhập câu nào", errorDetails(skipped), null);
        }
        int created = (int) plan.questions.stream().filter(q -> q.entry.valid() && q.entry.action == Action.CREATE).count();
        int updated = (int) plan.questions.stream().filter(q -> q.entry.valid() && q.entry.action == Action.UPDATE).count();
        int unchanged = (int) plan.entries().stream().filter(e -> e.valid() && e.action == Action.SKIP).count();
        int writes = (int) plan.entries().stream().filter(e -> e.valid() && e.action != Action.SKIP).count();
        if (writes == 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "import_empty", unchanged > 0
                    ? "Không có gì thay đổi: mọi mục đã khớp bản đang lưu" : "Không có câu hợp lệ nào để nhập");
        }
        var batch = batches.save(new ImportBatch(bankId, userId, req.source(), created + updated, updated, Instant.now(clock)));
        writer.write(bank, batch.getId(), plan);
        audit.record("IMPORT", "IMPORT_BATCH", batch.getId(), null, view(batch));
        return new ImportResult(batch.getId(), created + updated, skipped, created, updated, unchanged);
    }

    @Transactional(readOnly = true)
    public List<BatchView> history(long bankId) {
        if (!banks.existsById(bankId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi");
        }
        return batches.findTop50ByBankIdOrderByIdDesc(bankId).stream().map(ImportService::view).toList();
    }

    public static BatchView view(ImportBatch b) {
        return new BatchView(b.getId(), b.getBankId(), b.getUserId(), b.getSource(), b.getStatus(), b.getQuestionCount(),
                b.getCreatedAt(), b.getUndoneAt(), b.getUpdatedCount());
    }

    /** Đề kiểm tra đầu vào bắt buộc skill và chỉ nhận dạng chấm tự động nên chưa nằm trong nhập hàng loạt. */
    private QuestionBank importableBank(long bankId) {
        QuestionBank bank = banks.findById(bankId).filter(b -> !b.isExtra())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi"));
        if (bank.isPlacement()) {
            throw ApiException.validation("bank", "Đề kiểm tra đầu vào chưa hỗ trợ nhập hàng loạt");
        }
        return bank;
    }

    private static Map<String, String> errorDetails(List<SkippedRow> skipped) {
        Map<String, String> d = new LinkedHashMap<>();
        for (SkippedRow s : skipped.stream().limit(ERROR_DETAILS_MAX).toList()) {
            var e = s.errors().get(0);
            d.put(s.ref() != null && s.ref().contains("[") ? s.ref() : "dòng " + s.line(), e.field() + ": " + e.message());
        }
        return d;
    }

    // ---- Excel/Dán nhanh -> gói ----

    private static List<QuestionItem> items(List<SourceRow> rows) {
        List<QuestionItem> out = new ArrayList<>();
        for (SourceRow sr : rows) {
            out.add(item(sr));
        }
        return out;
    }

    private static QuestionItem item(SourceRow sr) {
        if (sr.error() != null) {
            return blank(new Origin(sr.sheet(), sr.line(), "row", sr.error()));
        }
        try {
            var cells = new RowCells();
            sr.cells().forEach(cells::put);
            return item(sr.template().toRequest(cells), new Origin(sr.sheet(), sr.line(), null, null));
        } catch (RowException e) {
            return blank(new Origin(sr.sheet(), sr.line(), e.field(), e.getMessage()));
        }
    }

    private static List<QuestionItem> rowItems(List<ConfirmRow> rows) {
        return rows.stream().map(r -> item(r.question(), new Origin(null, r.line(), null, null))).toList();
    }

    private static QuestionItem blank(Origin o) {
        return new QuestionItem(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, o);
    }

    /** Request CMS thành mục gói (1-1). Excel/Dán nhanh không có nhóm: groupId gửi thẳng ở bước xác nhận là dòng lỗi. */
    private static QuestionItem item(CreateQuestion r, Origin o) {
        if (r.groupId() != null) {
            return blank(new Origin(o.sheet(), o.line(), "groupId", "Nhóm không tồn tại hoặc thuộc bộ câu hỏi khác"));
        }
        List<ChoiceItem> choices = r.choices() == null ? null : r.choices().stream()
                .map(c -> c == null ? null : new ChoiceItem(c.label(), c.content(), c.contentHtml(), null, c.isCorrect(), c.explanation())).toList();
        return new QuestionItem(null, null, r.type(), r.variant(), r.sortOrder(), r.prompt(), r.promptHtml(), choices, r.payload(), r.answerKey(),
                r.explanation(), r.grammarElementCodes(), r.topicTags(), r.skill(), r.instruction(), r.transcriptExcerpt(), null, o);
    }
}
