package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.service.CmsBankAccess;
import com.pps.smartenglish.exercise.bulk.DuplicateFinder.Candidate;
import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.bulk.PlanModel.Source;
import com.pps.smartenglish.exercise.content.PromptHash;
import com.pps.smartenglish.exercise.domain.ImportBatch;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.Origin;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.dto.ImportDtos.BatchView;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmImport;
import com.pps.smartenglish.exercise.dto.ImportDtos.ConfirmRow;
import com.pps.smartenglish.exercise.dto.ImportDtos.Duplicate;
import com.pps.smartenglish.exercise.dto.ImportDtos.ImportResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.PreviewResult;
import com.pps.smartenglish.exercise.dto.ImportDtos.PreviewRow;
import com.pps.smartenglish.exercise.dto.ImportDtos.SkippedRow;
import com.pps.smartenglish.exercise.port.PublishedBankCheck;
import com.pps.smartenglish.exercise.repository.ImportBatchRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.service.CmsQuestionService;
import com.pps.smartenglish.exercise.validation.PayloadPreparers;
import com.pps.smartenglish.exercise.dto.ImportDtos.RowError;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.error.Msg;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nhập hàng loạt câu hỏi (FR-ADM-02, D-133, D-195): mọi nguồn (dán nhanh, Excel, JSON) thành một gói chuẩn rồi xem trước (không ghi gì)
 * và xác nhận một lô. Xác nhận nhận lại câu (Dán nhanh) hoặc cả gói (Excel, JSON) và kiểm lại từ đầu bằng cùng bộ luật như xem trước.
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
    private final PayloadPreparers preparers;
    private final ErrorMessages messages;

    private final CmsBankAccess access;
    private final PublishedBankCheck published;
    private final Semaphore wordReads;
    private final OfficeReadLimit readLimit;

    ImportService(QuestionBankRepository banks, ImportBatchRepository batches, CmsQuestionService cms,
                  PackagePlanner planner, PackageWriter writer, PackageJson packageJson, DuplicateFinder duplicates,
                  TemplateRegistry templates, ImportProperties props, AuditRecorder audit, Clock clock,
                  PayloadPreparers preparers, ErrorMessages messages, CmsBankAccess access, OfficeReadLimit readLimit,
                  PublishedBankCheck published) {
        this.published = published;
        this.readLimit = readLimit;
        this.access = access;
        this.wordReads = new Semaphore(props.maxWordReads());
        this.messages = messages;
        this.preparers = preparers;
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

    @Transactional(readOnly = true)
    public PreviewResult previewOffice(long bankId, byte[] data, Map<String, Long> mediaIds) {
        QuestionBank bank = importableBank(bankId);
        return OfficeImportFile.read(data, props, (pkg, word) -> word
                ? previewWord(bank, new WordSource(pkg, templates, props), mediaIds)
                : readLimit.excel(() -> previewRows(bank, new ExcelSource(pkg, templates, props), mediaIds)));
    }

    /** Dựng tài liệu Word tốn bộ nhớ: hết chỗ thì từ chối ngay, không xếp hàng giữ kết nối CSDL. */
    private PreviewResult previewWord(QuestionBank bank, ImportSource source, Map<String, Long> mediaIds) {
        if (!wordReads.tryAcquire()) {
            throw ApiException.rateLimited(5);
        }
        try {
            return previewRows(bank, source, mediaIds);
        } finally {
            wordReads.release();
        }
    }

    /** Không ghi gì vào CSDL (kể cả dấu vân tay của câu cũ, xem DuplicateFinder). */
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public PreviewResult preview(long bankId, ImportSource source, Map<String, Long> mediaIds) {
        return previewRows(importableBank(bankId), source, mediaIds);
    }

    private PreviewResult previewRows(QuestionBank bank, ImportSource source, Map<String, Long> mediaIds) {
        var parsed = source.read();
        if (parsed.rows().isEmpty()) {
            // Mọi sheet bị bỏ qua thường là file theo mẫu cũ: nói rõ để người soạn tải mẫu mới.
            var error = ApiException.of(HttpStatus.BAD_REQUEST, "import_empty");
            if (parsed.warnings().isEmpty()) {
                throw error;
            }
            throw error.message("import_empty_outdated",
                    String.join("; ", parsed.warnings().stream().limit(5).map(messages::text).toList()));
        }
        String name = source.name();
        Source mode = "PASTE".equals(name) ? Source.ROWS : Source.EXCEL;
        return preview(bank, name, ExcelRows.build(parsed.rows()), mode, parsed.warnings(), mediaIds);
    }

    /** File JSON theo gói pps-bank/1; khóa bắt buộc. Trả lại cả gói để giao diện gửi lại khi xác nhận. */
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public PreviewResult previewJson(long bankId, byte[] data, Map<String, Long> mediaIds) {
        QuestionBank bank = importableBank(bankId);
        return preview(bank, "JSON", packageJson.read(data), Source.JSON, List.of(), mediaIds);
    }

    private PreviewResult preview(QuestionBank bank, String source, BankPackage raw, Source mode, List<Msg> warnings,
                                  Map<String, Long> mediaIds) {
        var files = new MediaFiles(mediaIds);
        BankPackage pkg = files.resolve(raw);
        Plan plan = planner.plan(bank, preparers.prepareAll(pkg), Set.of(), mode, cms.grammarElements());
        List<Entry> entries = plan.entries();
        Map<Integer, List<Duplicate>> dups = duplicates.find(bank, candidates(plan, entries));
        List<PreviewRow> rows = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            rows.add(new PreviewRow(e.sheet, e.line, e.type, e.summary, e.valid(), view(e.errors), dups.getOrDefault(i, List.of()),
                    mode == Source.JSON ? null : e.request, e.kind.name(), e.key, e.action.name(), e.ref));
        }
        int valid = (int) entries.stream().filter(Entry::valid).count();
        return new PreviewResult(source, rows.size(), valid, rows.size() - valid, rows, warnings.stream().map(messages::text).toList(),
                warnings.stream().map(Msg::code).toList(), count(plan, Action.CREATE),
                count(plan, Action.UPDATE), count(plan, Action.SKIP), mode.positional ? pkg : null, files.missing());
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
            throw ApiException.of(HttpStatus.NOT_FOUND, "bank_not_found");
        }
        QuestionBank bank = importableBank(bankId);
        Source mode = confirmMode(req);
        if (mode == Source.ROWS && req.rows().size() > props.maxRows()) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_too_many_rows", props.maxRows());
        }
        BankPackage pkg = mode == Source.ROWS ? BankPackage.ofQuestions(rowItems(req.rows())) : req.pkg();
        Set<String> skip = req.skip() == null ? Set.of() : new HashSet<>(req.skip());
        Plan plan = planner.plan(bank, preparers.prepareAll(pkg), skip, mode, cms.grammarElements());
        List<SkippedRow> skipped = plan.entries().stream().filter(e -> !e.valid()).map(e -> new SkippedRow(e.line, view(e.errors), e.ref)).toList();
        if (!skipped.isEmpty() && !"SKIP_INVALID".equals(req.mode())) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_has_errors", skipped.size()).details(errorDetails(skipped));
        }
        int created = (int) plan.questions.stream().filter(q -> q.entry.valid() && q.entry.action == Action.CREATE).count();
        int updated = (int) plan.questions.stream().filter(q -> q.entry.valid() && q.entry.action == Action.UPDATE).count();
        int unchanged = (int) plan.entries().stream().filter(e -> e.valid() && e.action == Action.SKIP).count();
        int writes = (int) plan.entries().stream().filter(e -> e.valid() && e.action != Action.SKIP).count();
        if (writes == 0) {
            throw ApiException.of(HttpStatus.BAD_REQUEST, "import_empty").message(unchanged > 0 ? "import_empty_unchanged" : "import_empty_no_valid");
        }
        var batch = batches.save(new ImportBatch(bankId, userId, req.source(), created + updated, updated, Instant.now(clock)));
        writer.write(bank, batch.getId(), plan);
        published.requireStillPublishable(bankId);
        audit.record("IMPORT", "IMPORT_BATCH", batch.getId(), null, view(batch));
        return new ImportResult(batch.getId(), created + updated, skipped, created, updated, unchanged);
    }

    /** JSON gửi gói; Dán nhanh gửi rows; Excel gửi gói (từ bản xem trước có Phần, Nhóm, khóa) hoặc rows như trước. */
    private static Source confirmMode(ConfirmImport req) {
        boolean hasPkg = req.pkg() != null;
        boolean hasRows = req.rows() != null;
        if (hasPkg == hasRows) {
            throw ApiException.invalid("pkg", "import_pkg_xor_rows");
        }
        return switch (req.source()) {
            case "JSON" -> {
                if (!hasPkg) {
                    throw ApiException.invalid("pkg", "import_json_needs_pkg");
                }
                yield Source.JSON;
            }
            case "PASTE" -> {
                if (!hasRows) {
                    throw ApiException.invalid("rows", "import_paste_needs_rows");
                }
                yield Source.ROWS;
            }
            case "WORD" -> {
                if (!hasPkg) {
                    throw ApiException.invalid("pkg", "import_word_needs_pkg");
                }
                yield Source.EXCEL;
            }
            default -> hasPkg ? Source.EXCEL : Source.ROWS;
        };
    }

    @Transactional(readOnly = true)
    public List<BatchView> history(long bankId) {
        access.bank(bankId);
        return batches.findTop50ByBankIdOrderByIdDesc(bankId).stream().map(ImportService::view).toList();
    }

    public static BatchView view(ImportBatch b) {
        return new BatchView(b.getId(), b.getBankId(), b.getUserId(), b.getSource(), b.getStatus(), b.getQuestionCount(),
                b.getCreatedAt(), b.getUndoneAt(), b.getUpdatedCount());
    }

    QuestionBank importableBank(long bankId) {
        return access.bank(bankId);
    }

    private Map<String, String> errorDetails(List<SkippedRow> skipped) {
        Map<String, String> d = new LinkedHashMap<>();
        for (SkippedRow s : skipped.stream().limit(ERROR_DETAILS_MAX).toList()) {
            var e = s.errors().get(0);
            d.put(s.ref() != null && s.ref().contains("[") ? s.ref() : messages.text(Msg.of("import_line_ref", s.line())), e.field() + ": " + e.message());
        }
        return d;
    }

    private List<RowError> view(List<Problem> problems) {
        return problems.stream().map(p -> p.view(messages)).toList();
    }

    // ---- xác nhận theo rows -> gói ----

    private static List<QuestionItem> rowItems(List<ConfirmRow> rows) {
        return rows.stream().map(r -> ExcelRows.item(r.question(), new Origin(null, r.line(), null, null))).toList();
    }
}
