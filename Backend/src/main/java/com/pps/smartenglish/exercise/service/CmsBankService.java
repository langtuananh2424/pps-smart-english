package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.catalog.service.CatalogReferences;
import com.pps.smartenglish.catalog.service.CmsTopicLayoutService;
import com.pps.smartenglish.catalog.service.ContentRoot;
import com.pps.smartenglish.catalog.service.ContentTreeDeleter;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.listening.ListeningProperties;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.BankDetail;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.BankView;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateBank;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreatePlacementBank;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.GrammarElementView;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.PatchBank;
import com.pps.smartenglish.exercise.repository.GrammarElementRepository;
import com.pps.smartenglish.exercise.repository.PracticeSetRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.util.List;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CMS cho bộ câu hỏi (FR-ADM-02). Chạy cho ADMIN và EDITOR. */
@Service
public class CmsBankService {

    private static final Set<String> TIMED_AUTO_SKILLS = Set.of("LISTENING", "READING", "GRAMMAR");
    private static final int MAX_SKILL_SECONDS = 24 * 3600;
    private static final String CONFLICT = "bank_save_conflict";

    private final CmsBankAccess access;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final GrammarElementRepository grammar;
    private final CatalogReferences catalog;
    private final QuestionDetails details;
    private final CmsWrites writes;
    private final CmsGroupService groups;
    private final AuditRecorder audit;
    private final ListeningProperties listening;
    private final CmsExamBandService bands;
    private final PracticeSetRepository practiceSets;
    private final ContentTreeDeleter deleter;
    private final ReflexSetRules reflexRules;
    private final CmsTopicLayoutService layout;
    private final PracticeOnlyRule practiceOnly;

    CmsBankService(QuestionBankRepository banks, QuestionRepository questions, GrammarElementRepository grammar,
                   CatalogReferences catalog, QuestionDetails details, CmsWrites writes, AuditRecorder audit, CmsGroupService groups,
                   ListeningProperties listening, CmsExamBandService bands, PracticeSetRepository practiceSets,
                   ContentTreeDeleter deleter, ReflexSetRules reflexRules, CmsTopicLayoutService layout,
                   PracticeOnlyRule practiceOnly, CmsBankAccess access) {
        this.access = access;
        this.practiceOnly = practiceOnly;
        this.layout = layout;
        this.reflexRules = reflexRules;
        this.deleter = deleter;
        this.practiceSets = practiceSets;
        this.bands = bands;
        this.listening = listening;
        this.groups = groups;
        this.audit = audit;
        this.banks = banks;
        this.questions = questions;
        this.grammar = grammar;
        this.catalog = catalog;
        this.details = details;
        this.writes = writes;
    }

    @Transactional(readOnly = true)
    public List<BankView> list(long topicId) {
        requireTopic(topicId);
        List<QuestionBank> rows = banks.findByTopicIdOrderByIdAsc(topicId);
        var visible = java.util.Set.copyOf(access.visibleIds(rows.stream().map(QuestionBank::getId).toList()));
        return views(rows.stream().filter(b -> visible.contains(b.getId())).toList());
    }

    /** FR-TEST-01: đề kiểm tra đầu vào, mọi trạng thái; các thao tác còn lại dùng chung /banks/{id}. */
    @Transactional(readOnly = true)
    public List<BankView> listPlacement() {
        return views(banks.findByPurposeOrderByIdAsc(QuestionBank.PLACEMENT));
    }

    @Transactional
    public BankView createPlacement(CreatePlacementBank req) {
        var after = full(writes.save(banks, QuestionBank.placement(req.title().strip(), req.timeLimitSec(), req.kind()), CONFLICT), 0);
        audit.record("CREATE", "BANK", after.id(), null, after);
        return after;
    }

    @Transactional
    public BankView create(long topicId, CreateBank req) {
        access.requireMode(req.mode());
        access.requireTrialChange(req.isTrial(), false);
        requireTopic(topicId);
        requireLessonInTopic(req.lessonId(), topicId);
        var bank = new QuestionBank(topicId, req.lessonId(), req.title().strip(), Boolean.TRUE.equals(req.isTrial()));
        bank.setTimeLimitSec(req.timeLimitSec());
        bank.setSortOrder(layout.nextSortOrder(topicId));
        if (req.mode() != null) {
            bank.setMode(req.mode());
        }
        applyPlayback(bank, req.playbackMode(), req.playLimit());
        applyPassPct(bank, req.passPct());
        var after = full(writes.save(banks, bank, CONFLICT), 0);
        audit.record("CREATE", "BANK", after.id(), null, after);
        return after;
    }

    /** Bộ kèm câu hỏi đầy đủ gồm answerKey, isCorrect và thẻ, theo sortOrder. */
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public BankDetail get(long id) {
        QuestionBank bank = find(id);
        var rows = questions.findActiveByBankId(id);
        var topicLessons = bank.getTopicId() == null ? List.<CatalogReferences.LessonRef>of()
                : catalog.lessonsOfTopic(bank.getTopicId());
        return new BankDetail(full(bank, rows.size()), details.of(rows), groups.ofBank(id), topicLessons);
    }

    @Transactional
    public BankView patch(long id, PatchBank req) {
        QuestionBank bank = access.lockBank(id, "bank_not_found");
        access.requireTrialChange(req.isTrial(), bank.isTrial());
        var before = full(bank, questions.countByBankId(id));
        if (req.title() != null) {
            bank.setTitle(req.title().strip());
        }
        if (bank.isPlacement() && (req.lessonId() != null || Boolean.TRUE.equals(req.clearLesson()) || req.mode() != null)) {
            throw ApiException.invalid("mode", "placement_bank_mode_fixed");
        }
        if (bank.isPracticeSet() && req.lessonId() != null) {
            throw ApiException.invalid("lessonId", "practice_set_not_placement");
        }
        if (Boolean.TRUE.equals(req.clearLesson()) && req.lessonId() != null) {
            throw ApiException.invalid("lessonId", "fields_exclusive", "lessonId", "clearLesson");
        }
        if (Boolean.TRUE.equals(req.clearLesson())) {
            bank.setLessonId(null);
        } else if (req.lessonId() != null) {
            requireLessonInTopic(req.lessonId(), bank.getTopicId());
            bank.setLessonId(req.lessonId());
        }
        if (req.isTrial() != null) {
            bank.setTrial(req.isTrial());
        }
        if (req.timeLimitSec() != null) {
            bank.setTimeLimitSec(req.timeLimitSec());
        }
        if (req.mode() != null) {
            if (!bank.isPracticeSet() && !req.mode().equals(bank.getMode())) {
                var scope = access.scope();
                if (!scope.manage() || !scope.content()) {
                    throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
                }
            }
            practiceOnly.requireModeAllowed(id, req.mode()); // D-240
            bank.setMode(req.mode());
        }
        applyPlayback(bank, req.playbackMode(), req.playLimit());
        applyPassPct(bank, req.passPct());
        applyWritingTime(bank, req.writingTimeLimitSec());
        applySkillTimes(bank, req.skillTimeLimits());
        var after = full(writes.save(banks, bank, CONFLICT), questions.countByBankId(id));
        audit.record("UPDATE", "BANK", id, before, after);
        return after;
    }

    /** D-145: ngưỡng Đạt; vắng mặt = giữ nguyên (bộ mới giữ mặc định 70). Đề kiểm tra đầu vào không có đạt/chưa. */
    private void applyPassPct(QuestionBank bank, Integer passPct) {
        if (passPct == null) {
            return;
        }
        if (bank.isPlacement()) {
            throw ApiException.invalid("passPct", "placement_no_pass_pct");
        }
        bank.setPassPct(passPct);
    }

    /** D-262: thời gian phần Viết chỉ có ở đề đầu vào IELTS; vắng mặt = giữ nguyên. */
    private void applyWritingTime(QuestionBank bank, Integer seconds) {
        if (seconds == null) {
            return;
        }
        if (!QuestionBank.IELTS.equals(bank.getPlacementKind())) {
            throw ApiException.invalid("writingTimeLimitSec", "placement_writing_ielts_only");
        }
        bank.setWritingTimeLimitSec(seconds);
    }

    /** D-263: thời gian phần tự chấm của đề đầu vào IELTS; gửi thì thay cả bảng (khóa vắng = mặc định), vắng = giữ nguyên. */
    private void applySkillTimes(QuestionBank bank, Map<String, Integer> limits) {
        if (limits == null) {
            return;
        }
        if (!QuestionBank.IELTS.equals(bank.getPlacementKind())) {
            throw ApiException.invalid("skillTimeLimits", "placement_skill_time_ielts_only");
        }
        var table = new HashMap<String, Integer>();
        limits.forEach((skill, seconds) -> {
            if (!TIMED_AUTO_SKILLS.contains(skill)) {
                throw ApiException.invalid("skillTimeLimits", "placement_skill_invalid");
            }
            if (seconds == null) {
                return;
            }
            if (seconds < 1 || seconds > MAX_SKILL_SECONDS) {
                throw ApiException.invalid("skillTimeLimits", "placement_skill_time_range");
            }
            table.put(skill, seconds);
        });
        bank.setSkillTimeLimits(table.isEmpty() ? null : table);
    }

    /** D-135: chế độ phát audio và số lần nghe của chế độ Thi; đề kiểm tra đầu vào không có audio theo lượt nên chỉ FREE. */
    private void applyPlayback(QuestionBank bank, String playbackMode, Integer playLimit) {
        if (playbackMode != null) {
            if (bank.isPlacement() && !QuestionBank.FREE.equals(playbackMode)) {
                throw ApiException.invalid("playbackMode", "placement_playback_free");
            }
            bank.setPlaybackMode(playbackMode);
        }
        if (playLimit != null) {
            if (playLimit > listening.maxPlayLimit()) {
                throw ApiException.invalid("playLimit", "value_at_most", listening.maxPlayLimit());
            }
            bank.setPlayLimit(playLimit);
        }
    }

    /** Xóa cả bộ cùng câu hỏi; 409 has_dependents nếu có lượt làm bài hoặc bài giao. */
    @Transactional
    public void delete(long id) {
        QuestionBank bank = access.lockBank(id, "bank_not_found");
        deleter.delete(ContentRoot.BANK, id, full(bank, questions.countByBankId(id)));
    }

    /** Idempotent. Xuất bản cần ít nhất 1 câu; hạ xuống DRAFT thì luôn được. */
    @Transactional
    public BankView setPublished(long id, boolean published) {
        QuestionBank bank = access.lockBank(id, "bank_not_found");
        long count = questions.countByBankId(id);
        if (published && bank.isPlacement()) {
            throw ApiException.invalid("status", "placement_publish_route");
        }
        if (published && count == 0) {
            throw ApiException.invalid("questions", "publish_questions_required");
        }
        if (published && bank.isPracticeSet() && practiceSets.courseIds(id).isEmpty()) {
            throw ApiException.invalid("courseIds", "publish_courses_required");
        }
        if (published) {
            reflexRules.requirePublishable(id);
            bands.requireSkillsIfBanded(bank);
        }
        var before = full(bank, count);
        bank.setStatus(published ? QuestionBank.PUBLISHED : QuestionBank.DRAFT);
        var after = full(writes.save(banks, bank, CONFLICT), count);
        audit.record(published ? "PUBLISH" : "UNPUBLISH", "BANK", id, before, after);
        return after;
    }

    @Transactional(readOnly = true)
    public List<GrammarElementView> grammarElements() {
        return grammar.findAllByOrderBySortOrderAscIdAsc().stream()
                .map(e -> new GrammarElementView(e.getId(), e.getCode(), e.getName(), e.getColorHex(), e.getSortOrder())).toList();
    }

    private List<BankView> views(List<QuestionBank> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = questions.countByBankIds(rows.stream().map(QuestionBank::getId).toList()).stream()
                .collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> ((Number) r[1]).longValue()));
        var info = banks.findSkillAndIelts(rows.stream().map(QuestionBank::getId).toList()).stream()
                .collect(Collectors.toMap(r -> ((Number) r[0]).longValue(), r -> r));
        return rows.stream().map(b -> with(view(b, counts.getOrDefault(b.getId(), 0L)), info.get(b.getId()))).toList();
    }

    private void requireTopic(long topicId) {
        if (!catalog.topicExists(topicId)) {
            throw ApiException.of(HttpStatus.NOT_FOUND, "topic_not_found");
        }
    }

    /** lessonId null = không gắn bài. Bài phải thuộc đúng topic của bộ. */
    private void requireLessonInTopic(Long lessonId, long topicId) {
        if (lessonId != null && !catalog.lessonBelongsToTopic(lessonId, topicId)) {
            throw ApiException.invalid("lessonId", "lesson_not_in_topic");
        }
    }

    private QuestionBank find(long id) {
        return access.bank(id);
    }

    /** Bộ kèm kỹ năng và cờ IELTS của khóa chứa nó (D-161); đề đầu vào không thuộc khóa nên false. */
    private BankView full(QuestionBank b, long questionCount) {
        var info = banks.findSkillAndIelts(List.of(b.getId()));
        return with(view(b, questionCount), info.isEmpty() ? null : info.get(0));
    }

    private static BankView with(BankView v, Object[] info) {
        return info == null ? v : new BankView(v.id(), v.topicId(), v.lessonId(), v.title(), v.isTrial(), v.status(), v.questionCount(),
                v.timeLimitSec(), v.mode(), v.purpose(), v.playbackMode(), v.playLimit(), v.passPct(),
                (com.pps.smartenglish.catalog.domain.TopicSkill) info[1], Boolean.TRUE.equals(info[2]), v.placementKind(), v.writingTimeLimitSec(),
                v.skillTimeLimits());
    }

    public static BankView view(QuestionBank b, long questionCount) {
        return new BankView(b.getId(), b.getTopicId(), b.getLessonId(), b.getTitle(), b.isTrial(), b.getStatus(), questionCount,
                b.getTimeLimitSec(), b.getMode(), b.getPurpose(), b.getPlaybackMode(), b.getPlayLimit(), b.getPassPct(), null, false,
                b.getPlacementKind(), b.getWritingTimeLimitSec(), b.getSkillTimeLimits());
    }
}
