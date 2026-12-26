package com.pps.smartenglish.ai.service;

import com.pps.smartenglish.ai.domain.AiJob;
import com.pps.smartenglish.ai.domain.AiQuotaLedgerEntry;
import com.pps.smartenglish.ai.domain.AiQuotaLedgerEntry.Reason;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.repository.AiQuotaLedgerRepository;
import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-AI-04: lịch sử lượt của chính người dùng, đọc từ sổ cái (D-31, D-47). */
@Service
public class AiQuotaHistoryService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;

    /** source: PERIODIC (lượt định kỳ theo khóa) hoặc POOL (mua thêm); delta âm là trừ, dương là cộng/hoàn. */
    public record Entry(long id, Instant at, String reason, String label, String source, int delta, Long courseId, String courseTitle) {}

    private static final Map<String, String> TASK_LABEL = Map.of(
            "WRITING_GRADE", "Chấm bài viết",
            "SPEAKING_GRADE", "Chấm bài nói",
            "REWRITE_GRADE", "Chấm viết lại câu",
            "SCAFFOLD_FOLLOWUP", "Cam hỏi dẫn dắt",
            "SCAFFOLD_DRAFT", "Cam ghép bản nháp");

    private final AiQuotaLedgerRepository ledger;
    private final AiJobRepository jobs;
    private final CourseRepository courses;

    AiQuotaHistoryService(AiQuotaLedgerRepository ledger, AiJobRepository jobs, CourseRepository courses) {
        this.ledger = ledger;
        this.jobs = jobs;
        this.courses = courses;
    }

    @Transactional(readOnly = true)
    public CursorPage<Entry> list(long userId, String limit, String cursor) {
        int size = Cursors.size(limit, DEFAULT_LIMIT, MAX_LIMIT);
        var rows = ledger.findByUserIdAndIdLessThanOrderByIdDesc(userId, Cursors.decode(cursor), PageRequest.of(0, size + 1));
        boolean more = rows.size() > size;
        var page = more ? rows.subList(0, size) : rows;
        // Chỉ job của chính người dùng; ref_id của dòng khác loại (đơn hàng, link) không tra job.
        var jobIds = page.stream().filter(e -> e.getReason() == Reason.GRADING || e.getReason() == Reason.REFUND)
                .map(AiQuotaLedgerEntry::getRefId).filter(Objects::nonNull).toList();
        Map<Long, String> kinds = jobs.findAllById(jobIds).stream()
                .filter(j -> j.getUserId().equals(userId)).collect(Collectors.toMap(AiJob::getId, j -> j.getKind().name()));
        var courseIds = page.stream().map(AiQuotaLedgerEntry::getCourseId).filter(Objects::nonNull).distinct().toList();
        Map<Long, String> titles = courses.findAllById(courseIds).stream().collect(Collectors.toMap(Course::getId, Course::getTitle));
        List<Entry> data = page.stream().map(e -> new Entry(e.getId(), e.getCreatedAt(), e.getReason().name(),
                label(e, kinds.get(e.getRefId())), e.getSource().name(), e.getDelta(), e.getCourseId(), titles.get(e.getCourseId()))).toList();
        return new CursorPage<>(data, more ? Cursors.encode(page.get(page.size() - 1).getId()) : null);
    }

    private static String label(AiQuotaLedgerEntry e, String jobKind) {
        String task = jobKind == null ? "Chấm bài" : TASK_LABEL.getOrDefault(jobKind, "Chấm bài");
        return switch (e.getReason()) {
            case PURCHASE -> "Mua thêm lượt";
            case ACTIVATION_LINK -> "Nhận từ link kích hoạt";
            case GRADING -> task;
            case REFUND -> "Hoàn lượt: " + task.toLowerCase();
        };
    }
}
