package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.catalog.domain.Course;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.catalog.domain.PracticeSkill;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.CmsItem;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Create;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.CourseRef;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Detail;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.Patch;
import com.pps.smartenglish.exercise.dto.PracticeSetDtos.TopicRef;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.media.dto.MediaDtos.MediaFile;
import com.pps.smartenglish.media.service.MediaService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import com.pps.smartenglish.shared.web.CursorPage;
import com.pps.smartenglish.shared.web.Cursors;
import com.pps.smartenglish.shared.web.LikePattern;
import com.pps.smartenglish.shared.web.ListPage;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-187 (FR-EX-07): CMS đề luyện tập. Đề là một bộ câu hỏi purpose PRACTICE_SET; soạn câu, nhóm câu và xuất bản dùng lại
 * /banks/{id}/... của CmsQuestionController. Ở đây chỉ phần riêng: thông tin đề, ảnh bìa, khóa và topic gắn.
 */
@Service
public class CmsPracticeSetService {

    private static final String CONFLICT = "practice_set_save_conflict";
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;

    private final QuestionBankRepository banks;
    private final PracticeSetRepository sets;
    private final QuestionRepository questions;
    private final CourseRepository courses;
    private final MediaService media;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final CmsBankService bankService;
    private final PracticeOnlyRule practiceOnly;
    private final CmsBankAccess access;

    CmsPracticeSetService(QuestionBankRepository banks, PracticeSetRepository sets, QuestionRepository questions,
                          CourseRepository courses, MediaService media, CmsWrites writes, AuditRecorder audit, CmsBankService bankService,
                          PracticeOnlyRule practiceOnly, CmsBankAccess access) {
        this.access = access;
        this.practiceOnly = practiceOnly;
        this.banks = banks;
        this.sets = sets;
        this.questions = questions;
        this.courses = courses;
        this.media = media;
        this.writes = writes;
        this.audit = audit;
        this.bankService = bankService;
    }

    @Transactional(readOnly = true)
    public CursorPage<CmsItem> list(String q, String skill, Long courseId, String status, String page, String limit, String cursor) {
        var at = ListPage.of(page, limit, cursor, DEFAULT_LIMIT, MAX_LIMIT);
        if (status != null && !QuestionBank.DRAFT.equals(status) && !QuestionBank.PUBLISHED.equals(status)) {
            throw ApiException.invalid("status", "practice_set_status_invalid");
        }
        String key = LikePattern.contains(q);
        String skillCode = skill == null || skill.isBlank() ? null : parseSkill(skill);
        var found = sets.search(key, skillCode, courseId, status, Cursors.decode(at.cursor()), at.fetch(), at.offset());
        return at.result(found, Cursors::encode, () -> sets.countSearch(key, skillCode, courseId, status), this::items);
    }

    private List<CmsItem> items(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        var rows = banks.findAllById(ids).stream().sorted(Comparator.comparing(QuestionBank::getId).reversed()).toList();
        var questionCounts = counts(questions.countByBankIds(ids));
        var courseCounts = counts(sets.courseCounts(ids));
        var topicCounts = counts(sets.topicCounts(ids));
        var thumbs = media.files(rows.stream().map(QuestionBank::getThumbnailAssetId).filter(Objects::nonNull).toList());
        return rows.stream().map(b -> new CmsItem(b.getId(), b.getTitle(), b.getSkill(), b.getLevel(), b.getStatus(),
                questionCounts.getOrDefault(b.getId(), 0L), courseCounts.getOrDefault(b.getId(), 0L).intValue(),
                topicCounts.getOrDefault(b.getId(), 0L).intValue(), urlOf(thumbs, b.getThumbnailAssetId()), b.isTrial(), b.getMode())).toList();
    }

    @Transactional
    public Detail create(Create req) {
        access.requireTrialChange(req.isTrial(), false);
        var bank = QuestionBank.practiceSet(req.title().strip());
        bank.setDescription(blankToNull(req.description()));
        bank.setSkill(parseSkill(req.skill()));
        bank.setLevel(req.level());
        bank.setTrial(Boolean.TRUE.equals(req.isTrial()));
        bank.setTimeLimitSec(req.timeLimitSec());
        if (req.mode() != null) {
            bank.setMode(req.mode());
        }
        var courseIds = requireCourses(req.courseIds());
        var topicIds = requireTopics(req.topicIds(), courseIds);
        applyThumbnail(bank, req.thumbnailAssetId(), false);
        var saved = writes.save(banks, bank, CONFLICT);
        courseIds.forEach(c -> sets.addCourse(saved.getId(), c));
        topicIds.forEach(t -> sets.addTopic(saved.getId(), t));
        var after = detail(saved);
        audit.record("CREATE", "BANK", saved.getId(), null, after);
        return after;
    }

    @Transactional(readOnly = true)
    public Detail get(long id) {
        return detail(find(id));
    }

    @Transactional
    public Detail patch(long id, Patch req) {
        if (req.mode() != null) {
            banks.lockById(id); // D-240: tuần tự với lần thêm câu chỉ dùng ở bộ luyện tập
        }
        var bank = find(id);
        access.requireTrialChange(req.isTrial(), bank.isTrial());
        var before = detail(bank);
        if (req.title() != null) {
            bank.setTitle(req.title().strip());
        }
        if (cleared(req.clearDescription(), req.description(), "description", "clearDescription")) {
            bank.setDescription(null);
        } else if (req.description() != null) {
            bank.setDescription(blankToNull(req.description()));
        }
        if (req.skill() != null) {
            bank.setSkill(parseSkill(req.skill()));
        }
        if (cleared(req.clearLevel(), req.level(), "level", "clearLevel")) {
            bank.setLevel(null);
        } else if (req.level() != null) {
            bank.setLevel(req.level());
        }
        if (req.isTrial() != null) {
            bank.setTrial(req.isTrial());
        }
        if (req.mode() != null) {
            practiceOnly.requireModeAllowed(id, req.mode()); // D-240
            bank.setMode(req.mode());
        }
        if (cleared(req.clearTimeLimit(), req.timeLimitSec(), "timeLimitSec", "clearTimeLimit")) {
            bank.setTimeLimitSec(null);
        } else if (req.timeLimitSec() != null) {
            bank.setTimeLimitSec(req.timeLimitSec());
        }
        applyThumbnail(bank, req.thumbnailAssetId(), Boolean.TRUE.equals(req.clearThumbnail()));
        if (req.courseIds() != null || req.topicIds() != null) {
            replaceLinks(bank, req);
        }
        var saved = writes.save(banks, bank, CONFLICT);
        var after = detail(saved);
        audit.record("UPDATE", "BANK", id, before, after);
        return after;
    }

    /** Chỉ khi DRAFT; còn câu hỏi hoặc lượt làm tham chiếu thì in_use (luật xóa bộ chung). */
    @Transactional
    public void delete(long id) {
        if (!QuestionBank.DRAFT.equals(find(id).getStatus())) {
            throw ApiException.of(HttpStatus.CONFLICT, "practice_set_published");
        }
        bankService.delete(id);
    }

    /** courseIds/topicIds vắng mặt = giữ tập cũ; topic phải còn thuộc các khóa sau khi đổi. */
    private void replaceLinks(QuestionBank bank, Patch req) {
        long id = bank.getId();
        var courseIds = req.courseIds() != null ? requireCourses(req.courseIds()) : sets.courseIds(id);
        var topicIds = requireTopics(req.topicIds() != null ? req.topicIds() : sets.topicIds(id), courseIds);
        if (req.courseIds() != null) {
            sets.clearCourses(id);
            courseIds.forEach(c -> sets.addCourse(id, c));
        }
        if (req.topicIds() != null || req.courseIds() != null) {
            sets.clearTopics(id);
            topicIds.forEach(t -> sets.addTopic(id, t));
        }
    }

    private List<Long> requireCourses(List<Long> raw) {
        var ids = raw == null ? List.<Long>of() : raw.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw ApiException.invalid("courseIds", "practice_set_courses_required");
        }
        if (courses.findAllById(ids).size() != ids.size()) {
            throw ApiException.invalid("courseIds", "practice_set_course_unknown");
        }
        return ids;
    }

    private List<Long> requireTopics(List<Long> raw, List<Long> courseIds) {
        var ids = raw == null ? List.<Long>of() : raw.stream().filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty() && sets.topicsInCourses(ids, courseIds).size() != ids.size()) {
            throw ApiException.invalid("topicIds", "practice_set_topic_invalid");
        }
        return ids;
    }

    /** Cờ xóa bật mà vẫn gửi giá trị là mâu thuẫn. */
    private static boolean cleared(Boolean flag, Object value, String field, String flagName) {
        if (!Boolean.TRUE.equals(flag)) {
            return false;
        }
        if (value != null) {
            throw ApiException.invalid(field, "fields_exclusive", field, flagName);
        }
        return true;
    }

    private void applyThumbnail(QuestionBank bank, Long assetId, boolean clear) {
        if (clear && assetId != null) {
            throw ApiException.invalid("thumbnailAssetId", "fields_exclusive", "thumbnailAssetId", "clearThumbnail");
        }
        if (clear) {
            bank.setThumbnailAssetId(null);
        } else if (assetId != null) {
            media.requireImages(List.of(assetId));
            bank.setThumbnailAssetId(assetId);
        }
    }

    private Detail detail(QuestionBank b) {
        long id = b.getId();
        var courseRefs = courses.findAllById(sets.courseIds(id)).stream().sorted(Comparator.comparing(Course::getId))
                .map(c -> new CourseRef(c.getId(), c.getTitle())).toList();
        var topicIds = sets.topicIds(id);
        var topicRefs = topicIds.isEmpty() ? List.<TopicRef>of() : sets.topicRows(topicIds).stream()
                .map(r -> new TopicRef(((Number) r[0]).longValue(), (String) r[1], ((Number) r[2]).longValue(), (String) r[3])).toList();
        var thumb = b.getThumbnailAssetId() == null ? null : media.files(List.of(b.getThumbnailAssetId()));
        return new Detail(id, b.getTitle(), b.getDescription(), b.getSkill(), b.getLevel(), b.getStatus(), b.getMode(), b.getTimeLimitSec(),
                b.isTrial(), b.getThumbnailAssetId(), thumb == null ? null : urlOf(thumb, b.getThumbnailAssetId()), questions.countByBankId(id),
                courseRefs, topicRefs);
    }

    private QuestionBank find(long id) {
        return banks.findById(id).filter(QuestionBank::isPracticeSet)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "practice_set_not_found"));
    }

    /** Kỹ năng phải thuộc PracticeSkill; lưu dạng tên enum. */
    static String parseSkill(String raw) {
        try {
            return PracticeSkill.valueOf(raw.strip().toUpperCase()).name();
        } catch (IllegalArgumentException e) {
            throw ApiException.invalid("skill", "practice_skill_invalid");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private static String urlOf(Map<Long, MediaFile> files, Long assetId) {
        var f = assetId == null ? null : files.get(assetId);
        return f == null ? null : f.url();
    }

    static Map<Long, Long> counts(List<Object[]> rows) {
        Map<Long, Long> m = new HashMap<>();
        rows.forEach(r -> m.put(((Number) r[0]).longValue(), ((Number) r[1]).longValue()));
        return m;
    }
}
