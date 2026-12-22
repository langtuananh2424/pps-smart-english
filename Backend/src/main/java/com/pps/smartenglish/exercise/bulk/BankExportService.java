package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.bulk.ExportRows.StoredQuestion;
import com.pps.smartenglish.exercise.bulk.ImportSource.SourceRow;
import com.pps.smartenglish.exercise.bulk.PlanModel.Action;
import com.pps.smartenglish.exercise.bulk.PlanModel.Entry;
import com.pps.smartenglish.exercise.bulk.PlanModel.Plan;
import com.pps.smartenglish.exercise.bulk.PlanModel.Source;
import com.pps.smartenglish.exercise.bulk.TemplateWorkbook.Sheet;
import com.pps.smartenglish.exercise.domain.GrammarElement;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionTag;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.GroupItem;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionChoiceRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionTagRepository;
import com.pps.smartenglish.exercise.service.CmsQuestionService;
import com.pps.smartenglish.exercise.service.QuestionMediaService;
import com.pps.smartenglish.exercise.validation.PayloadPreparers;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xuất bộ câu hỏi ra Excel định dạng nhập (bulk-import-spec 9, PR 7c): Phần, Nhóm, câu chưa lưu trữ, kèm khóa để sửa rồi nhập lại vào cùng
 * bộ thì cập nhật. Câu, Phần, Nhóm chưa có khóa được gán Q{id}, P{id}, G{id} và lưu luôn. Trước khi trả file, mọi dòng được nhập thử
 * (không ghi): câu nhập lại không ra "Bỏ qua" thì chuyển sang cột JSON, nên file vừa xuất nhập lại ngay là không đổi gì.
 */
@Service
public class BankExportService {

    private static final Set<QuestionType> CMS_ONLY = java.util.EnumSet.of(QuestionType.SPEAKING_REFLEX, QuestionType.REFLEX_CLIP);

    /** Kết quả cho controller và audit. */
    public record Export(byte[] data, String filename, int questions, int keysAssigned, int jsonRows, int unverified, int skippedReflex) {}

    private final QuestionBankRepository banks;
    private final ImportService imports;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final QuestionChoiceRepository choices;
    private final QuestionTagRepository tags;
    private final QuestionMediaService questionMedia;
    private final CmsQuestionService cms;
    private final TemplateRegistry templates;
    private final TemplateWorkbook workbook;
    private final PackagePlanner planner;
    private final ImportProperties props;
    private final AuditRecorder audit;
    private final PayloadPreparers preparers;

    BankExportService(QuestionBankRepository banks, ImportService imports, QuestionRepository questions, QuestionGroupRepository groups,
                      QuestionChoiceRepository choices, QuestionTagRepository tags, QuestionMediaService questionMedia, CmsQuestionService cms,
                      TemplateRegistry templates, TemplateWorkbook workbook, PackagePlanner planner, ImportProperties props, AuditRecorder audit,
                      PayloadPreparers preparers) {
        this.banks = banks;
        this.imports = imports;
        this.questions = questions;
        this.groups = groups;
        this.choices = choices;
        this.tags = tags;
        this.questionMedia = questionMedia;
        this.cms = cms;
        this.templates = templates;
        this.workbook = workbook;
        this.planner = planner;
        this.props = props;
        this.audit = audit;
        this.preparers = preparers;
    }

    /** Một dòng câu sắp ghi ra file. */
    private static final class Row {
        final ImportTemplate template;
        final StoredQuestion stored;
        Map<String, String> cells;
        boolean json;

        Row(ImportTemplate template, StoredQuestion stored) {
            this.template = template;
            this.stored = stored;
        }
    }

    @Transactional
    public Export export(long bankId) {
        if (banks.lockById(bankId).isEmpty()) { // gán khóa tuần tự với lô nhập đang chạy vào cùng bộ
            throw new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi");
        }
        QuestionBank bank = imports.importableBank(bankId);
        List<QuestionGroup> allGroups = groups.findByBankIdOrderBySortOrderAscIdAsc(bankId);
        List<Question> active = questions.findActiveByBankId(bankId);
        // Bộ phản xạ nói và Clip phản xạ (D-247) chỉ soạn trong CMS nên không xuất ra Excel
        int skippedReflex = (int) active.stream().filter(q -> CMS_ONLY.contains(q.getType())).count();
        List<Question> exported = active.stream().filter(q -> !CMS_ONLY.contains(q.getType())).toList();
        int assigned = assignKeys(bankId, allGroups, exported);

        Map<Long, QuestionGroup> groupById = allGroups.stream().collect(Collectors.toMap(QuestionGroup::getId, Function.identity()));
        Set<Long> partIds = allGroups.stream().map(QuestionGroup::getPartId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<Map<String, String>> partRows = new ArrayList<>();
        List<Map<String, String>> groupRows = new ArrayList<>();
        for (QuestionGroup g : allGroups) {
            QuestionGroup parent = g.getPartId() == null ? null : groupById.get(g.getPartId());
            (partIds.contains(g.getId()) ? partRows : groupRows).add(ExportRows.groupCells(g, parent == null ? null : parent.getExternalKey()));
        }

        Map<String, GrammarElement> elements = cms.grammarElements();
        List<Row> rows = rows(exported, groupById, elements);
        rows.forEach(r -> r.cells = ExportRows.questionCells(r.template, r.stored, false));
        Set<Row> failed = verify(bank, rows, elements);
        failed.forEach(r -> {
            r.json = true;
            r.cells = ExportRows.questionCells(r.template, r.stored, true);
        });
        int unverified = failed.isEmpty() ? 0 : verify(bank, List.copyOf(failed), elements).size();
        int jsonRows = (int) rows.stream().filter(r -> r.json || r.cells.containsKey(ExcelColumns.DATA)).count();
        int unverifiedGroups = verifyGroups(bank, partRows, groupRows, elements);

        List<Sheet> sheets = new ArrayList<>();
        sheets.add(TemplateWorkbook.partSheet(partRows));
        sheets.add(TemplateWorkbook.groupSheet(groupRows));
        Map<ImportTemplate, List<Map<String, String>>> byTemplate = new LinkedHashMap<>();
        templates.all().forEach(t -> byTemplate.put(t, new ArrayList<>()));
        rows.forEach(r -> byTemplate.get(r.template).add(r.cells));
        byTemplate.forEach((t, list) -> sheets.add(TemplateWorkbook.questionSheet(t, list)));

        List<String> notes = new ArrayList<>();
        notes.add("# File xuất từ bộ \"" + bank.getTitle() + "\": " + rows.size() + " câu, " + partRows.size() + " Phần, " + groupRows.size()
                + " Nhóm. Sửa rồi nhập lại vào đúng bộ này để cập nhật theo khóa; dòng không sửa sẽ được bỏ qua.");
        notes.add("Câu dùng cột \"Dữ liệu (JSON)\": " + jsonRows + " (cột riêng của dạng không diễn tả được câu này; sửa JSON cẩn thận).");
        if (rows.size() > props.maxRows() || partRows.size() + groupRows.size() > props.maxGroups()) {
            notes.add("Mỗi lần nhập tối đa " + props.maxRows() + " câu và " + props.maxGroups()
                    + " Phần/Nhóm: chỉ giữ phần cần sửa (xóa các dòng còn lại) rồi nhập, hoặc chia thành nhiều file.");
        }
        if (skippedReflex > 0) {
            notes.add("Không xuất " + skippedReflex + " câu phản xạ nói hoặc Clip phản xạ: các dạng này soạn trong CMS.");
        }
        if (unverified + unverifiedGroups > 0) {
            notes.add("Có " + (unverified + unverifiedGroups) + " dòng nhập lại sẽ không ra \"Bỏ qua\" (dữ liệu cũ không còn khớp luật hiện tại); "
                    + "xem trước khi nhập sẽ báo cụ thể.");
        }
        byte[] data = workbook.write(TemplateWorkbook.guide(templates.all(), notes), sheets);

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("questions", rows.size());
        after.put("parts", partRows.size());
        after.put("groups", groupRows.size());
        after.put("keysAssigned", assigned);
        after.put("jsonRows", jsonRows);
        after.put("unverified", unverified + unverifiedGroups);
        audit.record("EXPORT_BANK", "QUESTION_BANK", bankId, null, after);
        return new Export(data, "bo-cau-hoi-" + bankId + ".xlsx", rows.size(), assigned, jsonRows, unverified + unverifiedGroups, skippedReflex);
    }

    /** Gán Q{id} cho câu, P{id}/G{id} cho Phần/Nhóm chưa có khóa; trùng khóa đang có thì thêm hậu tố -2, -3… */
    private int assignKeys(long bankId, List<QuestionGroup> allGroups, List<Question> exported) {
        int count = 0;
        Set<Long> partIds = allGroups.stream().map(QuestionGroup::getPartId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> groupKeys = allGroups.stream().map(QuestionGroup::getExternalKey).filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
        for (QuestionGroup g : allGroups) {
            if (g.getExternalKey() == null) {
                g.setExternalKey(free((partIds.contains(g.getId()) ? "P" : "G") + g.getId(), groupKeys));
                count++;
            }
        }
        // Khóa câu đã lưu trữ vẫn chiếm chỗ (nhập lại khóa đó sẽ khớp câu đã lưu trữ), nên tính cả câu đã lưu trữ.
        Set<String> questionKeys = questions.findByBankIdOrderBySortOrderAscIdAsc(bankId).stream().map(Question::getExternalKey)
                .filter(Objects::nonNull).collect(Collectors.toCollection(HashSet::new));
        for (Question q : exported) {
            if (q.getExternalKey() == null) {
                q.setExternalKey(free("Q" + q.getId(), questionKeys));
                count++;
            }
        }
        if (count > 0) {
            groups.flush();
            questions.flush();
        }
        return count;
    }

    private static String free(String base, Set<String> taken) {
        String key = base;
        for (int n = 2; !taken.add(key); n++) {
            key = base + "-" + n;
        }
        return key;
    }

    private List<Row> rows(List<Question> exported, Map<Long, QuestionGroup> groupById, Map<String, GrammarElement> elements) {
        List<Long> ids = exported.stream().map(Question::getId).toList();
        Map<Long, List<QuestionChoice>> ch = ids.isEmpty() ? Map.of() : choices.findByQuestionIdInOrderByLabelAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(QuestionChoice::getQuestionId));
        Map<Long, String> codeById = new HashMap<>();
        elements.values().forEach(e -> codeById.put(e.getId(), e.getCode()));
        Map<Long, List<String>> tg = ids.isEmpty() ? Map.of() : tags.findByQuestionIdIn(ids).stream().collect(Collectors.groupingBy(
                QuestionTag::getQuestionId, Collectors.mapping(t -> codeById.get(t.getGrammarElementId()), Collectors.toList())));
        var md = questionMedia.stored(ids);
        List<Row> rows = new ArrayList<>();
        for (Question q : exported) {
            ImportTemplate t = templates.templateOf(q.getType())
                    .orElseThrow(() -> new IllegalStateException("Thiếu mẫu nhập cho dạng " + q.getType()));
            QuestionGroup g = q.getGroupId() == null ? null : groupById.get(q.getGroupId());
            List<String> codes = tg.getOrDefault(q.getId(), List.of()).stream().filter(Objects::nonNull).sorted().toList();
            rows.add(new Row(t, new StoredQuestion(q, ch.getOrDefault(q.getId(), List.of()), codes, md.getOrDefault(q.getId(), List.of()),
                    g == null ? null : g.getExternalKey())));
        }
        return rows;
    }

    /** Nhập thử (không ghi) theo từng phần không quá trần số câu; trả các dòng không ra "Bỏ qua". Nhóm tra theo khóa đã lưu. */
    private Set<Row> verify(QuestionBank bank, List<Row> rows, Map<String, GrammarElement> elements) {
        Set<Row> failed = new HashSet<>();
        for (int from = 0; from < rows.size(); from += props.maxRows()) {
            List<Row> chunk = rows.subList(from, Math.min(rows.size(), from + props.maxRows()));
            List<QuestionItem> items = new ArrayList<>();
            for (int i = 0; i < chunk.size(); i++) {
                Row r = chunk.get(i);
                items.add(ExcelRows.question(new SourceRow(TemplateRegistry.sheetName(r.template), i + 2, r.template, r.cells, null,
                        SheetMarker.Section.QUESTION)));
            }
            // điền mặc định như lúc nhập thật (ImportService): trường máy chủ tự tính như stressedPhones (D-241) không có cột Excel
            BankPackage pkg = preparers.prepareAll(new BankPackage(BankPackage.FORMAT, List.of(), List.of(), items));
            Plan plan = planner.plan(bank, pkg, Set.of(), Source.EXCEL, elements);
            for (int i = 0; i < chunk.size(); i++) {
                Entry e = plan.questions.get(i).entry;
                if (!e.valid() || e.action != Action.SKIP) {
                    failed.add(chunk.get(i));
                }
            }
        }
        return failed;
    }

    /** Phần, Nhóm không có đường JSON dự phòng: chỉ đếm dòng nhập lại không ra "Bỏ qua" để ghi chú trong file. */
    private int verifyGroups(QuestionBank bank, List<Map<String, String>> partRows, List<Map<String, String>> groupRows,
                             Map<String, GrammarElement> elements) {
        List<GroupItem> all = new ArrayList<>();
        partRows.forEach(c -> all.add(groupItem(c, SheetMarker.Section.PARTS)));
        groupRows.forEach(c -> all.add(groupItem(c, SheetMarker.Section.GROUPS)));
        int bad = 0;
        int parts = partRows.size();
        for (int from = 0; from < all.size(); from += props.maxGroups()) {
            int to = Math.min(all.size(), from + props.maxGroups());
            List<GroupItem> p = new ArrayList<>();
            List<GroupItem> g = new ArrayList<>();
            for (int i = from; i < to; i++) {
                (i < parts ? p : g).add(all.get(i));
            }
            Plan plan = planner.plan(bank, new BankPackage(BankPackage.FORMAT, p, g, List.of()), Set.of(), Source.EXCEL, elements);
            bad += (int) plan.entries().stream().filter(e -> !e.valid() || e.action != Action.SKIP).count();
        }
        return bad;
    }

    private static GroupItem groupItem(Map<String, String> cells, SheetMarker.Section section) {
        var pkg = ExcelRows.build(List.of(new SourceRow(section.name(), 2, null, cells, null, section)));
        return section == SheetMarker.Section.PARTS ? pkg.partList().get(0) : pkg.groupList().get(0);
    }
}
