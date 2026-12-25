package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.dto.DeletePreview;
import com.pps.smartenglish.catalog.dto.DeletePreview.Counts;
import com.pps.smartenglish.exercise.service.CmsBankAccess;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.error.ErrorMessages;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xóa cả nhánh nội dung (FR-ADM-01, FR-ADM-02): thu thập id nhánh, kiểm tra chặn, rồi xóa hàng loạt từ con lên cha
 * trong một transaction. Dùng SQL hàng loạt vì một khóa có thể có hàng nghìn câu hỏi; không nạp từng entity.
 */
@Service
public class ContentTreeDeleter {

    private static final String QUESTIONS = ContentBlockers.QUESTIONS;
    private static final String RULES = "(select id from forced_listening_rules where bank_id in (:banks))";
    private static final String GROUPS = "(select id from question_groups where bank_id in (:banks))";

    /** Con trước cha để không vi phạm khóa ngoại. Bảng ON DELETE CASCADE (gợi ý, media, FAQ, phụ đề, glossary) tự đi theo. */
    private static final List<String> STEPS = List.of(
            // bỏ tham chiếu từ ngoài nhánh vào bộ bị xóa (bộ ngoài nhánh thì không đụng tới)
            "update courses set exam_bank_id = null where exam_bank_id in (:banks)",
            "update topics set chapter_test_bank_id = null where chapter_test_bank_id in (:banks)",
            "delete from question_choices where question_id in " + QUESTIONS,
            "delete from question_grammar_tags where question_id in " + QUESTIONS,
            "delete from questions where bank_id in (:banks)",
            "delete from forced_listening_group_thresholds where rule_id in " + RULES + " or group_id in " + GROUPS,
            "delete from forced_listening_rules where bank_id in (:banks)",
            "delete from question_groups where bank_id in (:banks)",
            "delete from import_batches where bank_id in (:banks)",
            "delete from exam_band_rules where bank_id in (:banks)",
            "delete from practice_set_courses where bank_id in (:banks)",
            "delete from practice_set_topics where bank_id in (:banks)",
            "delete from question_banks where id in (:banks)",
            "delete from flashcard_sets where id in (:flashcards)",
            "delete from lessons where id in (:lessons)",
            "delete from topic_sections where topic_id in (:topics)",
            "delete from unlock_overrides where topic_id in (:topics)",
            "delete from topics where id in (:topics)",
            "delete from course_levels where id in (:levels)",
            "delete from course_lag_thresholds where course_id in (:courses)",
            "delete from courses where id in (:courses)");

    private final NamedParameterJdbcTemplate jdbc;
    private final ContentBlockers blockers;
    private final AuditRecorder audit;
    private final ErrorMessages messages;

    private final CmsBankAccess access;

    ContentTreeDeleter(NamedParameterJdbcTemplate jdbc, ContentBlockers blockers, AuditRecorder audit, ErrorMessages messages,
                       CmsBankAccess access) {
        this.access = access;
        this.messages = messages;
        this.jdbc = jdbc;
        this.blockers = blockers;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public DeletePreview preview(ContentRoot root, long id) {
        requireExists(root, id);
        if (root == ContentRoot.BANK) {
            access.bank(id);
        }
        var full = collect(root, id);
        var manage = access.scope().manage();
        var branch = manage ? full : visible(full);
        var found = blockers.find(branch);
        if (!manage) {
            blockers.addAuthoringBlockers(branch, branch.banks().size() != full.banks().size(), found);
        }
        return new DeletePreview(counts(branch), found.values().stream().map(messages::text).toList());
    }

    /** before: view của mục gốc, ghi vào nhật ký cùng số lượng đã xóa theo loại. 409 has_dependents nếu bị chặn. */
    @Transactional
    public void delete(ContentRoot root, long id, Object before) {
        boolean manage = access.scope().manage();
        if (!manage) {
            lock(root.table, List.of(id));
        }
        var full = collect(root, id);
        if (!manage) {
            lock("lessons", full.lessons());
            lock("question_banks", full.banks());
            lock("flashcard_sets", full.flashcards());
        }
        var branch = manage ? full : visible(full);
        var found = blockers.find(branch);
        if (!manage) {
            blockers.addAuthoringBlockers(branch, branch.banks().size() != full.banks().size(), found);
        }
        if (!found.isEmpty()) {
            var details = new LinkedHashMap<String, String>();
            found.forEach((key, blocker) -> details.put(key, messages.text(blocker)));
            throw ApiException.of(HttpStatus.CONFLICT, "has_dependents", found.values()).details(details);
        }
        var counts = counts(branch);
        var params = branch.params();
        try {
            STEPS.forEach(sql -> jdbc.update(sql, params));
        } catch (DataIntegrityViolationException e) {
            // đua với lượt ghi mới của học viên hoặc bảng chưa được liệt kê: không xóa gì (rollback)
            throw CmsWrites.inUse();
        }
        audit.record("DELETE", root.auditType, id, Map.of("item", before, "deleted", counts), null);
    }

    private void lock(String table, List<Long> ids) {
        if (!ids.isEmpty()) {
            jdbc.queryForList("select id from " + table + " where id in (:ids) order by id for update",
                    Map.of("ids", ids), Long.class);
        }
    }

    private ContentBranch visible(ContentBranch branch) {
        return new ContentBranch(branch.courses(), branch.levels(), branch.topics(), branch.lessons(),
                access.visibleIds(branch.banks()), branch.flashcards());
    }

    private void requireExists(ContentRoot root, long id) {
        Long n = jdbc.queryForObject("select count(*) from " + root.table + " where id = :id", Map.of("id", id), Long.class);
        if (n == null || n == 0) {
            throw ApiException.of(HttpStatus.NOT_FOUND, root.notFoundCode);
        }
    }

    private ContentBranch collect(ContentRoot root, long id) {
        var one = List.of(id);
        var none = List.<Long>of();
        var courses = root == ContentRoot.COURSE ? one : none;
        var levels = switch (root) {
            case COURSE -> ids("select id from course_levels where course_id = :id", id);
            case LEVEL -> one;
            default -> none;
        };
        var topics = switch (root) {
            case COURSE, LEVEL -> ids("select id from topics where level_id in (:ids)", levels);
            case TOPIC -> one;
            default -> none;
        };
        var lessons = switch (root) {
            case COURSE, LEVEL, TOPIC -> ids("select id from lessons where topic_id in (:ids)", topics);
            case LESSON -> one;
            default -> none;
        };
        // gồm bộ đã "Gỡ khỏi bài" (lesson_id null nhưng topic_id còn)
        var banks = root == ContentRoot.BANK ? one : ids("select id from question_banks where topic_id in (:ids) or lesson_id in (:lids)",
                new MapSqlParameterSource().addValue("ids", sentinel(topics)).addValue("lids", sentinel(lessons)));
        var flashcards = switch (root) {
            case COURSE, LEVEL, TOPIC -> ids("select id from flashcard_sets where topic_id in (:ids)", topics);
            case FLASHCARD -> one;
            default -> none;
        };
        return new ContentBranch(courses, levels, topics, lessons, banks, flashcards);
    }

    private Counts counts(ContentBranch b) {
        Long questions = jdbc.queryForObject("select count(*) from questions where bank_id in (:banks)", b.params(), Long.class);
        return new Counts(b.levels().size(), b.topics().size(), b.lessons().size(), b.banks().size(), questions == null ? 0 : questions,
                b.flashcards().size());
    }

    private List<Long> ids(String sql, long id) {
        return jdbc.queryForList(sql, Map.of("id", id), Long.class);
    }

    private List<Long> ids(String sql, List<Long> parents) {
        return jdbc.queryForList(sql, Map.of("ids", sentinel(parents)), Long.class);
    }

    private List<Long> ids(String sql, MapSqlParameterSource params) {
        return jdbc.queryForList(sql, params, Long.class);
    }

    private static List<Long> sentinel(List<Long> ids) {
        return ids.isEmpty() ? List.of(-1L) : ids;
    }
}
