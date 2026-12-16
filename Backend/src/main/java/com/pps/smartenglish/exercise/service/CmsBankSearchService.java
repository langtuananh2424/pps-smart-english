package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.BankSearchDtos.BankSearchItem;
import com.pps.smartenglish.exercise.dto.BankSearchDtos.BankTopicCount;
import com.pps.smartenglish.exercise.repository.BankSearchRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-ADM-02: tìm bộ câu hỏi trên toàn CMS, phân trang con trỏ. Quyền cms.content do SecurityConfig. */
@Service
public class CmsBankSearchService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    static final int MAX_QUERY = 100;

    private final BankSearchRepository repo;

    CmsBankSearchService(BankSearchRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public CursorPage<BankSearchItem> search(String q, Long courseId, Long topicId, String status, String limit, String cursor) {
        String st = status == null || status.isBlank() ? null : status.strip();
        if (st != null && !QuestionBank.DRAFT.equals(st) && !QuestionBank.PUBLISHED.equals(st)) {
            throw ApiException.validation("status", "Phải là DRAFT hoặc PUBLISHED");
        }
        int size = Cursors.size(limit, DEFAULT_LIMIT, MAX_LIMIT);
        long before = Cursors.decode(cursor);
        var rows = repo.search(pattern(q), courseId, topicId, st, before, size + 1);
        boolean more = rows.size() > size;
        var page = more ? rows.subList(0, size) : rows;
        List<BankSearchItem> items = page.stream().map(CmsBankSearchService::item).toList();
        return new CursorPage<>(items, more ? Cursors.encode(items.get(size - 1).id()) : null);
    }

    @Transactional(readOnly = true)
    public List<BankTopicCount> countByTopic() {
        return repo.countByTopic().stream().map(r -> new BankTopicCount(num(r[0]), num(r[1]), num(r[2]), num(r[3]))).toList();
    }

    /** Chứa chuỗi q (không phân biệt hoa thường); % _ ! trong q được thoát để chỉ khớp đúng ký tự đó. */
    static String pattern(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String s = q.strip();
        if (s.length() > MAX_QUERY) {
            throw ApiException.validation("q", "Từ khóa dài quá " + MAX_QUERY + " ký tự");
        }
        return "%" + s.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static BankSearchItem item(Object[] r) {
        return new BankSearchItem(num(r[0]), (String) r[1], (String) r[2], (String) r[3], Boolean.TRUE.equals(r[4]), (String) r[5],
                num(r[6]), num(r[7]), (String) r[8], num(r[9]), (String) r[10], instant(r[11]));
    }

    private static Long num(Object o) {
        return o == null ? null : ((Number) o).longValue();
    }

    private static Instant instant(Object o) {
        return switch (o) {
            case Instant i -> i;
            case OffsetDateTime d -> d.toInstant();
            case Timestamp t -> t.toInstant();
            case null -> null;
            default -> throw new IllegalStateException("Kiểu thời gian không hỗ trợ: " + o.getClass());
        };
    }
}
