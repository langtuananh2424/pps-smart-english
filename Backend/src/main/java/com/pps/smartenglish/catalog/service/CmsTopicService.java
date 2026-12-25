package com.pps.smartenglish.catalog.service;

import com.pps.smartenglish.catalog.domain.ContentStatus;
import com.pps.smartenglish.catalog.domain.CourseLevel;
import com.pps.smartenglish.catalog.domain.Topic;
import com.pps.smartenglish.catalog.dto.CmsDtos.CreateTopic;
import com.pps.smartenglish.catalog.dto.CmsDtos.PatchTopic;
import com.pps.smartenglish.catalog.dto.CmsDtos.TopicView;
import com.pps.smartenglish.catalog.port.BankAccess;
import com.pps.smartenglish.catalog.port.TopicBanks;
import com.pps.smartenglish.catalog.repository.CourseLevelRepository;
import com.pps.smartenglish.catalog.repository.CourseRepository;
import com.pps.smartenglish.catalog.repository.LessonRepository;
import com.pps.smartenglish.catalog.repository.TopicRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CMS cho Topic. level_id không đổi sau khi tạo. */
@Service
public class CmsTopicService {

    private static final String CONFLICT = "topic_save_conflict";

    private final TopicRepository topics;
    private final CourseLevelRepository levels;
    private final CourseRepository courses;
    private final LessonRepository lessons;
    private final TopicBanks banks;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final ContentTreeDeleter deleter;
    private final BankAccess access;

    CmsTopicService(TopicRepository topics, CourseLevelRepository levels, CourseRepository courses, LessonRepository lessons,
                    TopicBanks banks, CmsWrites writes, AuditRecorder audit,
                    ContentTreeDeleter deleter, BankAccess access) {
        this.access = access;
        this.deleter = deleter;
        this.banks = banks;
        this.courses = courses;
        this.audit = audit;
        this.topics = topics;
        this.levels = levels;
        this.lessons = lessons;
        this.writes = writes;
    }

    @Transactional
    public TopicView create(long levelId, CreateTopic req) {
        var level = levels.findById(levelId)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "level_not_found"));
        // không nói rõ isFreeTrial: topic đầu của level đầu mà khóa chưa có học thử thì mặc định học thử (D-57)
        boolean manage = access.scope().manage();
        if (Boolean.TRUE.equals(req.isFreeTrial()) && !manage) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden"); // D-260
        }
        boolean free = req.isFreeTrial() != null ? req.isFreeTrial() : manage && isFirstTopicOfFirstLevel(level);
        var topic = new Topic(levelId, req.title().strip(), req.sortOrder() == null ? 0 : req.sortOrder(), free);
        topic.setSkill(req.skill());
        var saved = writes.save(topics, topic, CONFLICT);
        if (saved.isFreeTrial()) {
            keepSingleFreeTrial(saved);
        }
        var after = view(saved);
        audit.record("CREATE", "TOPIC", after.id(), null, after);
        return after;
    }

    @Transactional
    public TopicView patch(long id, PatchTopic req) {
        var scope = access.scope();
        boolean chapterTest = req.chapterTestBankId() != null || Boolean.TRUE.equals(req.clearChapterTest())
                || req.chapterTestRetakes() != null;
        boolean content = req.title() != null || req.sortOrder() != null
                || req.skill() != null || Boolean.TRUE.equals(req.clearSkill());
        if ((chapterTest && !scope.manage()) || (content && !scope.content())) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
        }
        Topic topic = find(id);
        // D-260: chỉ cms.manage đổi cờ học thử; form gửi lại đúng giá trị đang có thì vẫn cho
        boolean trialChanged = req.isFreeTrial() != null && req.isFreeTrial() != topic.isFreeTrial();
        if (trialChanged && !scope.manage()) {
            throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
        }
        var before = view(topic);
        if (req.title() != null) {
            topic.setTitle(req.title().strip());
        }
        if (req.sortOrder() != null) {
            topic.setSortOrder(req.sortOrder());
        }
        if (req.skill() != null) {
            topic.setSkill(req.skill());
        } else if (Boolean.TRUE.equals(req.clearSkill())) {
            topic.setSkill(null);
        }
        applyChapterTest(topic, req);
        if (trialChanged) {
            topic.setFreeTrial(req.isFreeTrial());
            if (req.isFreeTrial()) {
                keepSingleFreeTrial(topic);
            }
        }
        var after = view(writes.save(topics, topic, CONFLICT));
        audit.record("UPDATE", "TOPIC", id, before, after);
        return view(topic, scope.manage());
    }

    /** Xóa cả nhánh (bài, bộ câu hỏi kể cả bộ đã gỡ khỏi bài); 409 has_dependents nếu có dữ liệu học viên. */
    @Transactional
    public void delete(long id) {
        deleter.delete(ContentRoot.TOPIC, id, view(find(id)));
    }

    /** Idempotent. Xuất bản topic không tự xuất bản bài con. */
    @Transactional
    public TopicView setPublished(long id, boolean published) {
        Topic topic = find(id);
        var before = view(topic);
        topic.setStatus(published ? ContentStatus.PUBLISHED : ContentStatus.DRAFT);
        var after = view(writes.save(topics, topic, CONFLICT));
        audit.record(published ? "PUBLISH" : "UNPUBLISH", "TOPIC", id, before, after);
        return view(topic, access.scope().manage());
    }

    /**
     * D-118: kiểm tra chương là bộ câu hỏi mode EXAM của chính topic, không trùng bài thi cuối khóa và không dùng cho topic khác.
     * clearChapterTest bỏ gắn; không dùng cùng chapterTestBankId.
     */
    private void applyChapterTest(Topic topic, PatchTopic req) {
        if (Boolean.TRUE.equals(req.clearChapterTest())) {
            if (req.chapterTestBankId() != null) {
                throw ApiException.invalid("clearChapterTest", "not_with", "chapterTestBankId");
            }
            topic.setChapterTestBankId(null);
        }
        if (req.chapterTestBankId() != null) {
            Long bankId = req.chapterTestBankId();
            if (!banks.isTopicExam(topic.getId(), bankId)) {
                throw ApiException.invalid("chapterTestBankId", "chapter_test_bank_invalid");
            }
            if (courses.findByExamBankId(bankId).isPresent()
                    || topics.findByChapterTestBankId(bankId).filter(o -> !o.getId().equals(topic.getId())).isPresent()) {
                throw ApiException.invalid("chapterTestBankId", "chapter_test_bank_used");
            }
            topic.setChapterTestBankId(bankId);
        }
        if (req.chapterTestRetakes() != null) {
            topic.setChapterTestRetakes(req.chapterTestRetakes());
        }
    }

    private boolean isFirstTopicOfFirstLevel(CourseLevel level) {
        courses.lockById(level.getCourseId());
        return !topics.existsByLevelId(level.getId())
                && levels.findByCourseIdOrderBySortOrderAscIdAsc(level.getCourseId()).get(0).getId().equals(level.getId())
                && topics.findFreeTrialByCourse(level.getCourseId()).isEmpty();
    }

    /**
     * D-57: mỗi khóa tối đa một topic học thử; bật topic này thì tắt các topic khác của khóa. Khóa dòng course trước
     * để hai lần bật đồng thời chạy tuần tự (topic không có course_id nên không có unique index chặn ở DB).
     */
    private void keepSingleFreeTrial(Topic topic) {
        Long courseId = levels.findById(topic.getLevelId()).orElseThrow().getCourseId();
        courses.lockById(courseId);
        for (Topic other : topics.findFreeTrialByCourse(courseId)) {
            if (!other.getId().equals(topic.getId())) {
                var before = view(other);
                other.setFreeTrial(false);
                audit.record("UPDATE", "TOPIC", other.getId(), before, view(other));
            }
        }
    }

    private Topic find(long id) {
        return topics.findById(id).orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "topic_not_found"));
    }

    static TopicView view(Topic t) {
        return view(t, true);
    }

    static TopicView view(Topic t, boolean showExam) {
        return new TopicView(t.getId(), t.getLevelId(), t.getTitle(), t.getSortOrder(), t.isFreeTrial(), t.getSkill(), t.getStatus(),
                showExam ? t.getChapterTestBankId() : null, showExam ? t.getChapterTestRetakes() : 0);
    }
}
