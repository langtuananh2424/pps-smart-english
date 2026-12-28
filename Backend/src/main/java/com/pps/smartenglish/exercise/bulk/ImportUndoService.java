package com.pps.smartenglish.exercise.bulk;

import com.pps.smartenglish.exercise.service.CmsBankAccess;
import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.dto.ImportDtos.UndoResult;
import com.pps.smartenglish.exercise.port.PublishedBankCheck;
import com.pps.smartenglish.exercise.repository.ImportBatchRepository;
import com.pps.smartenglish.exercise.repository.QuestionChoiceRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionTagRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Hoàn tác một lô nhập (D-138, D-205, D-209): lô sau đã cập nhật cùng câu hoặc nhóm thì phải hoàn tác trước. Câu tạo mới: chưa có người dùng tham chiếu thì xóa, đã có (lượt làm, phiên viết,
 * nói, bài giao...) thì chỉ ẩn bằng archived_at để lịch sử học viên còn nguyên. Câu và nhóm được cập nhật: khôi phục bản trước lô từ
 * ảnh chụp, trừ câu đã có học viên làm sau lần cập nhật (giữ bản đã nhập để không phá dữ liệu học viên). Nhóm/Phần tạo mới bị xóa
 * khi không còn câu hay nhóm con.
 */
@Service
public class ImportUndoService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ImportBatchRepository batches;
    private final QuestionRepository questions;
    private final QuestionGroupRepository groups;
    private final QuestionChoiceRepository choices;
    private final QuestionTagRepository tags;
    private final ImportSnapshots snapshots;
    private final AuditRecorder audit;
    private final Clock clock;

    private final CmsBankAccess access;
    private final PublishedBankCheck published;

    ImportUndoService(ImportBatchRepository batches, QuestionRepository questions, QuestionGroupRepository groups,
                      QuestionChoiceRepository choices, QuestionTagRepository tags, ImportSnapshots snapshots, AuditRecorder audit,
                      Clock clock, CmsBankAccess access, PublishedBankCheck published) {
        this.published = published;
        this.access = access;
        this.batches = batches;
        this.questions = questions;
        this.groups = groups;
        this.choices = choices;
        this.tags = tags;
        this.snapshots = snapshots;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public UndoResult undo(long batchId) {
        var batch = batches.lockById(batchId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "import_batch_not_found"));
        access.lockBank(batch.getBankId(), "import_batch_not_found");
        if ("UNDONE".equals(batch.getStatus())) {
            throw ApiException.of(HttpStatus.CONFLICT, "import_already_undone");
        }
        batches.findNewestDependent(batch.getBankId(), batchId).ifPresent(later -> {
            throw ApiException.of(HttpStatus.CONFLICT, "import_undo_order", TIME.format(later.getCreatedAt()));
        });
        var before = ImportService.view(batch);
        Instant now = Instant.now(clock);
        int[] kept = restoreGroupsAndQuestions(batchId, now);
        int[] removed = removeCreatedQuestions(batchId, now);
        removeCreatedGroups(batchId);
        published.requireStillPublishable(batch.getBankId());
        batch.undo(now);
        batches.save(batch);
        var result = new UndoResult(batchId, removed[0], removed[1] + kept[2], kept[0], kept[1]);
        audit.record("UNDO_IMPORT", "IMPORT_BATCH", batchId, before, ImportService.view(batch));
        return result;
    }

    /** Khôi phục nhóm và câu được cập nhật. @return {số câu đã khôi phục, số câu giữ bản đã nhập vì đã có học viên làm, số câu ẩn lại}. */
    private int[] restoreGroupsAndQuestions(long batchId, Instant now) {
        Map<Long, JsonNode> qs = snapshots.load(batchId, ImportSnapshots.QUESTION);
        Set<Long> used = qs.isEmpty() ? Set.of() : new HashSet<>(questions.usedQuestionIds(qs.keySet()));
        int restored = 0;
        int kept = 0;
        int hidden = 0;
        for (var snap : qs.entrySet()) {
            Question q = questions.findById(snap.getKey()).orElse(null);
            if (q == null) {
                continue; // câu đã bị xóa sau lô
            }
            boolean wasArchived = snap.getValue().path("archived").asBoolean(); // lô này đã đưa câu ẩn hiện lại
            if (wasArchived) {
                q.archive(now);
            }
            if (used.contains(q.getId())) {
                if (wasArchived) {
                    questions.save(q);
                    hidden++;
                } else {
                    kept++;
                }
                continue;
            }
            snapshots.restoreQuestion(q, snap.getValue());
            questions.save(q);
            restored++;
        }
        for (var snap : snapshots.load(batchId, ImportSnapshots.GROUP).entrySet()) {
            QuestionGroup g = groups.findById(snap.getKey()).orElse(null);
            if (g == null) {
                continue;
            }
            List<Long> members = questions.findIdsByGroupIdIn(List.of(g.getId()));
            if (!members.isEmpty() && !questions.usedQuestionIds(members).isEmpty()) {
                continue; // nhóm có câu đã có học viên làm: không đổi bài đọc, audio, bố cục dưới chân họ
            }
            Long partId = snap.getValue().hasNonNull("partId") ? snap.getValue().get("partId").asLong() : null;
            snapshots.restoreGroup(g, snap.getValue(), partId != null && groups.existsById(partId));
            groups.save(g);
        }
        questions.flush();
        return new int[] {restored, kept, hidden};
    }

    /** @return {số câu đã xóa, số câu bị ẩn}. */
    private int[] removeCreatedQuestions(long batchId, Instant now) {
        List<Question> rows = questions.findByImportBatchId(batchId);
        List<Long> all = rows.stream().map(Question::getId).toList();
        Set<Long> used = all.isEmpty() ? Set.of() : new HashSet<>(questions.usedQuestionIds(all));
        List<Question> toArchive = rows.stream().filter(q -> used.contains(q.getId())).toList();
        List<Question> toDelete = rows.stream().filter(q -> !used.contains(q.getId())).toList();
        toArchive.stream().filter(q -> q.getArchivedAt() == null).forEach(q -> q.archive(now));
        questions.saveAll(toArchive);
        if (!toDelete.isEmpty()) {
            List<Long> ids = toDelete.stream().map(Question::getId).toList();
            choices.deleteByQuestionIdIn(ids);
            tags.deleteByQuestionIdIn(ids);
            choices.flush();
            tags.flush();
            questions.deleteAll(toDelete);
            questions.flush();
        }
        return new int[] {toDelete.size(), toArchive.size()};
    }

    /** Nhóm con trước, Phần sau; còn câu (kể cả câu lưu trữ) hoặc nhóm con thì giữ lại. */
    private void removeCreatedGroups(long batchId) {
        List<QuestionGroup> created = groups.findByImportBatchId(batchId);
        created.stream().sorted(Comparator.comparing((QuestionGroup g) -> g.getPartId() == null)).forEach(g -> {
            if (!questions.existsByGroupId(g.getId()) && !groups.existsByPartId(g.getId())) {
                groups.delete(g);
                groups.flush();
            }
        });
    }
}
