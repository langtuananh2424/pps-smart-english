package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.BankSearchDtos.BankSearchItem;
import com.pps.smartenglish.exercise.dto.BankSearchDtos.BankTopicCount;
import com.pps.smartenglish.exercise.repository.BankSearchRepository;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.ListPage;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-ADM-02: tìm bộ câu hỏi trên toàn CMS, phân trang theo số trang hoặc con trỏ. Quyền cms.content do SecurityConfig. */
@Service
public class CmsBankSearchService {

    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 100;
    static final int MAX_QUERY = 100;

    private final BankSearchRepository repo;

    private final CmsBankAccess access;

    CmsBankSearchService(BankSearchRepository repo, CmsBankAccess access) {
        this.access = access;
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public CursorPage<BankSearchItem> search(String q, Long courseId, Long topicId, String status, String mode, Boolean trial,
                                             String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        String st = oneOf("status", status, QuestionBank.DRAFT, QuestionBank.PUBLISHED);
        String md = oneOf("mode", mode, QuestionBank.PRACTICE, QuestionBank.EXAM);
        String like = pattern(q);
        var scope = access.scope();
        var rows = repo.search(like, courseId, topicId, st, md, trial, scope.content(), scope.manage(), Cursors.decode(at.cursor()), at.fetch(), at.offset()).stream()
                .map(CmsBankSearchService::item).toList();
        return at.result(rows, b -> Cursors.encode(b.id()), () -> repo.countSearch(like, courseId, topicId, st, md, trial, scope.content(), scope.manage()), Function.identity());
    }

    /** Rỗng = không lọc (null). */
    private static String oneOf(String field, String raw, String a, String b) {
        String v = raw == null || raw.isBlank() ? null : raw.strip();
        if (v != null && !a.equals(v) && !b.equals(v)) {
            throw ApiException.invalid(field, "value_either", a, b);
        }
        return v;
    }

    @Transactional(readOnly = true)
    public List<BankTopicCount> countByTopic() {
        var scope = access.scope();
        return repo.countByTopic(scope.content(), scope.manage()).stream().map(r -> new BankTopicCount(num(r[0]), num(r[1]), num(r[2]), num(r[3]))).toList();
    }

    /** Chứa chuỗi q (không phân biệt hoa thường); % _ ! trong q được thoát để chỉ khớp đúng ký tự đó. */
    static String pattern(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String s = q.strip();
        if (s.length() > MAX_QUERY) {
            throw ApiException.invalid("q", "search_too_long", MAX_QUERY);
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
            default -> throw new IllegalStateException("Unsupported time type: " + o.getClass());
        };
    }
}
