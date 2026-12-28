package com.pps.smartenglish.exercise.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.GapFillVariant;
import com.pps.smartenglish.exercise.domain.MatchVariant;
import com.pps.smartenglish.exercise.domain.GrammarElement;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.content.RichText;
import com.pps.smartenglish.media.config.MediaProperties;
import com.pps.smartenglish.exercise.domain.QuestionChoice;
import com.pps.smartenglish.exercise.domain.QuestionTag;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.ChoiceInput;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.CreateQuestion;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.PatchQuestion;
import com.pps.smartenglish.exercise.dto.CmsQuestionDtos.QuestionDetail;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.port.PublishedBankCheck;
import com.pps.smartenglish.exercise.repository.ExamBandRuleRepository;
import com.pps.smartenglish.exercise.repository.GrammarElementRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionChoiceRepository;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.QuestionTagRepository;
import com.pps.smartenglish.exercise.repository.StudentAnswerRepository;
import com.pps.smartenglish.exercise.validation.QuestionDraft;
import com.pps.smartenglish.exercise.validation.QuestionDraft.ChoiceDraft;
import com.pps.smartenglish.exercise.validation.OrderIds;
import com.pps.smartenglish.exercise.validation.PayloadPreparers;
import com.pps.smartenglish.exercise.validation.QuestionValidators;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CMS cho câu hỏi (FR-ADM-02). Mọi thay đổi nội dung đi qua validator của đúng dạng. Đáp án đổi thật sự thì answer_version
 * tăng; bài cũ được chấm lại khi Admin xác nhận (RegradeService), không tự động.
 */
@Service
public class CmsQuestionService {

    /** Giới hạn cột chữ thuần: questions.prompt (DTO cũng 5000) và question_choices.content varchar(500). */
    private static final int QUESTION_TEXT_MAX = 5000;
    private static final int CHOICE_TEXT_MAX = 500;
    private static final String WRITING = "WRITING";
    private static final String SPEAKING = "SPEAKING";

    private final QuestionRepository questions;
    private final QuestionBankRepository banks;
    private final QuestionChoiceRepository choices;
    private final QuestionTagRepository tags;
    private final GrammarElementRepository grammar;
    private final StudentAnswerRepository answers;
    private final QuestionValidators validators;
    private final QuestionDetails details;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final GraderRegistry graders;
    private final QuestionGroupRepository groups;
    private final RichText rich;
    private final GroupLayoutCheck layoutCheck;
    private final ExamBandRuleRepository bandRules;
    private final ReflexSetRules reflexRules;
    private final MediaProperties media;
    private final PayloadPreparers preparers;
    private final PracticeOnlyRule practiceOnly;
    private final PublishedBankCheck published;

    private final CmsBankAccess access;

    CmsQuestionService(QuestionRepository questions, QuestionBankRepository banks, QuestionChoiceRepository choices,
                       QuestionTagRepository tags, GrammarElementRepository grammar, StudentAnswerRepository answers,
                       QuestionValidators validators, QuestionDetails details, CmsWrites writes, AuditRecorder audit,
                       GraderRegistry graders, QuestionGroupRepository groups, RichText rich,
                       GroupLayoutCheck layoutCheck, ExamBandRuleRepository bandRules, ReflexSetRules reflexRules,
                       MediaProperties media, PayloadPreparers preparers, PracticeOnlyRule practiceOnly, CmsBankAccess access,
                       PublishedBankCheck published) {
        this.published = published;
        this.access = access;
        this.preparers = preparers;
        this.practiceOnly = practiceOnly;
        this.reflexRules = reflexRules;
        this.media = media;
        this.bandRules = bandRules;
        this.layoutCheck = layoutCheck;
        this.groups = groups;
        this.rich = rich;
        this.audit = audit;
        this.graders = graders;
        this.questions = questions;
        this.banks = banks;
        this.choices = choices;
        this.tags = tags;
        this.grammar = grammar;
        this.answers = answers;
        this.validators = validators;
        this.details = details;
        this.writes = writes;
    }

    @Transactional
    public QuestionDetail create(long bankId, CreateQuestion req) {
        QuestionBank bank = access.lockBank(bankId, "bank_not_found");
        var question = insert(bank, prepare(bank, req, elements()), req.sortOrder() == null ? 0 : req.sortOrder(), null);
        published.requireStillPublishable(bankId);
        var after = one(question);
        audit.record("CREATE", "QUESTION", question.getId(), null, after);
        return after;
    }

    /** Kết quả kiểm tra một câu: đủ để ghi mà không phải kiểm lại. Nhập hàng loạt dùng chung với create (cùng một bộ luật). */
    public record Prepared(CreateQuestion req, QuestionType type, String prompt, String promptHtml, QuestionDraft draft,
                           Set<Long> tagIds, String skill) {}

    /** Danh mục yếu tố ngữ pháp theo mã; nạp một lần cho cả lô thay vì mỗi câu. */
    public Map<String, GrammarElement> grammarElements() {
        return elements();
    }

    /** Kiểm tra toàn bộ như khi tạo câu đơn lẻ (làm sạch HTML, validator theo dạng, thẻ) nhưng chưa ghi gì. */
    public Prepared prepare(QuestionBank bank, CreateQuestion req, Map<String, GrammarElement> elements) {
        return prepare(bank, req, elements, null, true, true);
    }

    /**
     * Như prepare nhưng không đọc nhóm trong DB và không kiểm chéo layout: gói nhập có thể đặt câu vào nhóm chưa lưu nên người gọi
     * kiểm layout riêng (GroupLayoutCheck.checkMembers). previousPayload: payload cũ khi cập nhật, để ORDER giữ id khối cũ.
     * Gói nhập đã qua PayloadPreparers.prepareAll (một lượt tra từ điển cho cả gói) nên không điền lại từng câu: từ không có trong
     * từ điển phát âm không bị tra lại cả file mỗi dòng (D-240).
     */
    public Prepared prepareDetached(QuestionBank bank, CreateQuestion req, Map<String, GrammarElement> elements, JsonNode previousPayload) {
        return prepare(bank, req, elements, previousPayload, false, false);
    }

    private Prepared prepare(QuestionBank bank, CreateQuestion req, Map<String, GrammarElement> elements, JsonNode previousPayload,
                             boolean groupInDb, boolean fillDefaults) {
        QuestionType type = parseType(req.type());
        requireSkillRules(bank, type, req.skill());
        requireIeltsBank(bank, type, req.variant());
        requirePlainSpeaking(bank, type, req.variant());
        practiceOnly.requireAllowed(bank, type);
        Set<Long> assets = new LinkedHashSet<>();
        Text prompt = text("promptHtml", "prompt", req.prompt(), req.promptHtml(), QUESTION_TEXT_MAX, assets);
        if (groupInDb) {
            requireGroupInBank(req.groupId(), bank.getId());
        }
        JsonNode payload = QuestionValidators.normalize(req.payload());
        var draft = new QuestionDraft(fillDefaults ? preparers.prepare(type, payload) : payload, QuestionValidators.normalize(req.answerKey()),
                drafts(req.choices(), assets), req.variant(), req.topicTags());
        rich.requireReady(assets);
        validators.validate(type, draft, elements.keySet());
        draft = new QuestionDraft(OrderIds.scramble(type, draft.payload(), previousPayload), draft.answerKey(), draft.choices(), draft.variant(),
                draft.topicTags());
        if (groupInDb) {
            layoutCheck.checkQuestion(type, draft.variant(), draft.payload(), draft.answerKey(), req.groupId(), null, null);
        }
        return new Prepared(req, type, prompt.plain(), prompt.html(), draft, tagIds(req.grammarElementCodes(), elements),
                skillOf(bank, type, req.skill()));
    }

    /** Ghi câu đã kiểm tra; không ghi nhật ký (người gọi ghi một lần cho cả thao tác). batchId null = soạn tay. */
    @Transactional
    public Question insert(QuestionBank bank, Prepared p, int sortOrder, Long batchId) {
        return insert(bank, p, sortOrder, batchId, p.req().groupId(), null);
    }

    /** groupId và externalKey do người gọi quyết (gói nhập: nhóm vừa tạo trong cùng lô, khóa ổn định). */
    @Transactional
    public Question insert(QuestionBank bank, Prepared p, int sortOrder, Long batchId, Long groupId, String externalKey) {
        var req = p.req();
        var entity = new Question(bank.getId(), p.type(), p.prompt(), p.draft().payload(), p.draft().answerKey(), req.explanation(),
                sortOrder);
        entity.setSkill(p.skill());
        entity.setVariant(p.draft().variant());
        if (p.draft().topicTags() != null) {
            entity.setTopicTags(p.draft().topicTags());
        }
        entity.setPromptHtml(p.promptHtml());
        entity.setGroupId(groupId);
        entity.setInstruction(blankToNull(req.instruction()));
        entity.setTranscriptExcerpt(blankToNull(req.transcriptExcerpt()));
        entity.setImportBatchId(batchId);
        entity.setExternalKey(externalKey);
        var question = writes.save(questions, entity, "question_save_conflict");
        saveChoices(question.getId(), p.draft().choices());
        saveTags(question.getId(), p.tagIds());
        reflexRules.requireStillValid(bank.getId(), bank.getStatus()); // cả nhập hàng loạt: vi phạm thì rollback cả lô
        return question;
    }

    /**
     * Nhập lại theo khóa: ghi đè nội dung câu CHƯA có lượt làm bằng bản đã kiểm (người gọi chặn câu đã dùng). Tăng answer_version khi
     * cách chấm đổi, giống patch (D-205); không chấm lại. Không ghi nhật ký, người gọi ghi một lần cho cả lô.
     */
    @Transactional
    public Question update(Question q, Prepared p, int sortOrder, Long groupId) {
        var req = p.req();
        List<QuestionChoice> oldChoices = choices.findByQuestionIdInOrderByLabelAscIdAsc(List.of(q.getId()));
        JsonNode oldPayload = QuestionValidators.normalize(q.getPayload());
        boolean gradingChanged = !Objects.equals(p.draft().answerKey(), QuestionValidators.normalize(q.getAnswerKey()))
                || !Objects.equals(p.draft().variant(), q.getVariant()) || !sameChoices(p.draft().choices(), oldChoices, true)
                || !Objects.equals(gradingPayload(p.type(), p.draft().payload()), gradingPayload(p.type(), oldPayload));
        q.setType(p.type());
        q.setVariant(p.draft().variant());
        q.setTopicTags(p.draft().topicTags() == null ? List.of() : p.draft().topicTags());
        q.setPrompt(p.prompt());
        q.setPromptHtml(p.promptHtml());
        q.setPayload(p.draft().payload());
        q.setAnswerKey(p.draft().answerKey());
        q.setExplanation(req.explanation());
        q.setSkill(p.skill());
        q.setGroupId(groupId);
        q.setInstruction(blankToNull(req.instruction()));
        q.setTranscriptExcerpt(blankToNull(req.transcriptExcerpt()));
        q.setSortOrder(sortOrder);
        if (gradingChanged && p.type() != QuestionType.WRITING) {
            q.bumpAnswerVersion();
        }
        syncChoices(q.getId(), p.draft().choices(), oldChoices);
        replaceTags(q.getId(), p.tagIds());
        var saved = writes.save(questions, q, "question_save_conflict");
        reflexRules.requireStillValid(q.getBankId(), banks.findById(q.getBankId()).map(QuestionBank::getStatus).orElse(null));
        return saved;
    }

    /** Bản đã kiểm có khác câu đang lưu không (không tính media, người gọi so riêng); không khác thì nhập lại bỏ qua. */
    public static boolean differs(Question q, List<QuestionChoice> oldChoices, Set<Long> oldTagIds, Prepared p, int sortOrder, Long groupId) {
        var req = p.req();
        return q.getType() != p.type() || !Objects.equals(q.getVariant(), p.draft().variant())
                || !q.getTopicTags().equals(p.draft().topicTags() == null ? List.of() : List.copyOf(new LinkedHashSet<>(p.draft().topicTags())))
                || !Objects.equals(q.getPrompt(), p.prompt()) || !Objects.equals(q.getPromptHtml(), p.promptHtml())
                || !Objects.equals(q.getGroupId(), groupId) || !Objects.equals(q.getInstruction(), blankToNull(req.instruction()))
                || !Objects.equals(q.getTranscriptExcerpt(), blankToNull(req.transcriptExcerpt()))
                || !Objects.equals(QuestionValidators.normalize(q.getPayload()), p.draft().payload())
                || !Objects.equals(QuestionValidators.normalize(q.getAnswerKey()), p.draft().answerKey())
                || !Objects.equals(q.getExplanation(), req.explanation()) || !Objects.equals(q.getSkill(), p.skill())
                || q.getSortOrder() != sortOrder || !oldTagIds.equals(p.tagIds()) || !sameChoices(p.draft().choices(), oldChoices);
    }

    /**
     * Chỉ kiểm tra lại nội dung khi nội dung thật sự đổi; gửi lại đúng dữ liệu cũ không tính là đổi (dữ liệu cũ không bị ép
     * theo luật mới). Câu đã có bài nộp vẫn sửa được đáp án (rồi Admin chấm lại), nhưng không đổi dạng và không bỏ lựa chọn.
     */
    @Transactional
    public QuestionDetail patch(long id, PatchQuestion req) {
        Question q = find(id);
        var before = one(q);
        banks.lockById(q.getBankId()); // D-240: như create
        var bank = banks.findById(q.getBankId()).orElseThrow();
        var newType = req.type() != null ? parseType(req.type()) : q.getType();
        // Đổi sang câu Viết đầu vào không cần gửi skill: skill cũ không được mang theo.
        String skill = req.skill() != null || placementSkill(bank, newType) != null ? skillOf(bank, newType, req.skill()) : q.getSkill();
        requireSkillRules(bank, newType, skill);
        if (newType != q.getType()) {
            requireIeltsBank(bank, newType, null); // câu biến thể IELTS đã có trong bộ thường được giữ nguyên
            practiceOnly.requireAllowed(bank, newType);
        }
        q.setSkill(skill);
        Set<Long> assets = new LinkedHashSet<>();
        List<QuestionChoice> oldChoices = choices.findByQuestionIdInOrderByLabelAscIdAsc(List.of(id));
        if (req.topicTags() != null) {
            QuestionValidators.validateTopicTags(req.topicTags());
            q.setTopicTags(req.topicTags());
        }
        boolean touchesContent = req.type() != null || req.payload() != null || req.answerKey() != null
                || req.choices() != null || req.variant() != null;
        if (touchesContent) {
            String variant = req.variant() == null ? (newType == q.getType() ? q.getVariant() : null) : variantOf(req.variant());
            requirePlainSpeaking(bank, newType, variant);
            // Scramble trước khi so sánh: gửi lại đúng payload cũ giữ id cũ nên không tính là đổi (không tăng phiên bản đáp án).
            JsonNode given = req.payload() != null ? preparers.prepare(newType, QuestionValidators.normalize(req.payload())) : q.getPayload();
            JsonNode payload = OrderIds.scramble(newType, QuestionValidators.normalize(given), q.getPayload());
            JsonNode key = QuestionValidators.normalize(req.answerKey() != null ? req.answerKey() : q.getAnswerKey());
            List<ChoiceDraft> newChoices = req.choices() != null ? drafts(req.choices(), assets) : draftsOf(oldChoices);

            JsonNode oldPayload = QuestionValidators.normalize(q.getPayload());
            boolean keyChanged = !Objects.equals(key, QuestionValidators.normalize(q.getAnswerKey()))
                    || !Objects.equals(variant, q.getVariant());
            boolean contentChanged = keyChanged || !Objects.equals(payload, oldPayload) || !sameChoices(newChoices, oldChoices);
            // Thay cỡ, vị trí ảnh hoặc hướng dẫn số đáp án cần chọn không đổi cách chấm (D-196, D-202).
            boolean gradingChanged = keyChanged || !sameChoices(newChoices, oldChoices, true)
                    || !Objects.equals(gradingPayload(newType, payload), gradingPayload(newType, oldPayload));
            if (newType != q.getType() || contentChanged) {
                if (!Objects.equals(variant, q.getVariant())) {
                    requireIeltsBank(bank, newType, variant);
                }
                rich.requireReady(assets);
                requireUnlocked(id, q, newType, newChoices, oldChoices);
                validators.validate(newType, new QuestionDraft(payload, key, newChoices, variant, q.getTopicTags()), elements().keySet());
                q.setType(newType);
                q.setVariant(variant);
                q.setPayload(payload);
                q.setAnswerKey(key);
                syncChoices(id, newChoices, oldChoices);
                if (gradingChanged && newType != QuestionType.WRITING) {
                    q.bumpAnswerVersion(); // WRITING sửa đề tự do: không chấm lại nên không cần phiên bản
                }
            }
        }
        if (req.promptHtml() != null) {
            Set<Long> promptAssets = new LinkedHashSet<>();
            Text prompt = text("promptHtml", "prompt", null, req.promptHtml(), QUESTION_TEXT_MAX, promptAssets);
            rich.requireReady(promptAssets);
            q.setPrompt(prompt.plain());
            q.setPromptHtml(prompt.html());
        } else if (req.prompt() != null) {
            q.setPrompt(req.prompt().strip());
            q.setPromptHtml(null); // sửa chữ thuần thì bản HTML cũ không còn đúng
        }
        if (req.groupId() != null) {
            Long newGroup = groupIdOf(req.groupId(), q.getBankId());
            requireQuizScopeUnchanged(id, q, newGroup);
            q.setGroupId(newGroup);
        }
        if (req.instruction() != null) {
            q.setInstruction(blankToNull(req.instruction())); // chuỗi rỗng = xóa
        }
        if (req.transcriptExcerpt() != null) {
            q.setTranscriptExcerpt(blankToNull(req.transcriptExcerpt())); // chuỗi rỗng = xóa
        }
        if (req.explanation() != null) {
            q.setExplanation(req.explanation());
        }
        if (req.sortOrder() != null) {
            q.setSortOrder(req.sortOrder());
        }
        if (req.grammarElementCodes() != null) {
            replaceTags(id, tagIds(req.grammarElementCodes(), elements()));
        }
        layoutCheck.checkQuestion(q.getType(), q.getVariant(), q.getPayload(), q.getAnswerKey(), q.getGroupId(), id, q.getSortOrder());
        var after = one(writes.save(questions, q, "question_save_conflict"));
        reflexRules.requireStillValid(bank.getId(), bank.getStatus());
        published.requireStillPublishable(bank.getId());
        audit.record("UPDATE", "QUESTION", id, before, after);
        return after;
    }

    /** Xóa luôn lựa chọn và thẻ của câu; còn bài nộp hoặc phiên viết tham chiếu thì in_use và rollback toàn bộ. */
    @Transactional
    public void delete(long id) {
        Question q = find(id);
        audit.record("DELETE", "QUESTION", id, one(q), null);
        choices.deleteByQuestionId(id);
        tags.deleteByQuestionId(id);
        choices.flush();
        writes.delete(questions, q);
        banks.findById(q.getBankId()).ifPresent(b -> reflexRules.requireStillValid(b.getId(), b.getStatus()));
        published.requireStillPublishable(q.getBankId());
    }

    /**
     * D-161: biến thể riêng của IELTS (điền chỗ trống, nối cặp) chỉ dùng trong bộ của khóa IELTS. D-261: đề đầu vào (không thuộc
     * khóa) vẫn dùng được biến thể có bố cục (bảng, ghi chú, bản đồ...).
     */
    private void requireIeltsBank(QuestionBank bank, QuestionType type, String variant) {
        boolean ieltsOnly = (type == QuestionType.GAP_FILL && GapFillVariant.isIeltsOnly(variant))
                || (type == QuestionType.MATCH && MatchVariant.isIeltsOnly(variant));
        boolean placementLayout = bank.isPlacement()
                && (type == QuestionType.MATCH || (ieltsOnly && GapFillVariant.fromCode(variant).slotOnly()));
        if (ieltsOnly && !placementLayout && !banks.findIelts(bank.getId()).orElse(false)) {
            throw ApiException.invalid("type", "question_type_ielts_only");
        }
    }

    /**
     * Đề đầu vào: bắt buộc skill và chỉ dạng tự chấm (không WRITING/SPEAKING/REWRITE). Bộ thi khóa (D-164): skill tùy chọn,
     * bắt buộc ở bước lưu bảng band/xuất bản (CmsExamBandService). Viết/Nói tự suy skill từ dạng câu (D-167). Bộ luyện tập: không có skill.
     */
    private void requireSkillRules(QuestionBank bank, QuestionType type, String skill) {
        String manual = placementSkill(bank, type);
        if (manual != null) { // D-262: câu Viết, Nói đầu vào chỉ ở đề IELTS, skill do hệ thống đặt
            boolean writing = WRITING.equals(manual);
            if (!QuestionBank.IELTS.equals(bank.getPlacementKind())) {
                throw ApiException.invalid("type", writing ? "placement_writing_ielts_only" : "placement_speaking_ielts_only");
            }
            if (skill != null && !manual.equals(skill)) {
                throw ApiException.invalid("skill", writing ? "placement_writing_skill" : "placement_speaking_skill");
            }
            return;
        }
        if (WRITING.equals(skill) || SPEAKING.equals(skill)) {
            String own = WRITING.equals(skill) ? "placement_writing_skill" : "placement_speaking_skill";
            throw ApiException.invalid("skill", bank.isPlacement() ? own : "question_skill_invalid");
        }
        if (!bank.isPlacement()) {
            if (skill != null && !QuestionBank.EXAM.equals(bank.getMode())) {
                throw ApiException.invalid("skill", "skill_only_exam_bank");
            }
            boolean auto = graders.isAutoGraded(type);
            if (skill != null && !auto) { // D-167: Viết/Nói có skill suy từ dạng câu, không nhận skill gửi kèm
                throw ApiException.invalid("skill", "skill_only_auto_graded");
            }
            if (skill == null && auto && QuestionBank.EXAM.equals(bank.getMode())
                    && !bandRules.findByBankIdOrderBySkillAscMinPercentAsc(bank.getId()).isEmpty()) {
                throw ApiException.invalid("skill", "skill_required_band_table");
            }
            return;
        }
        if (skill == null) {
            throw ApiException.invalid("skill", "skill_required_placement");
        }
        if (!graders.isAutoGraded(type)) {
            throw ApiException.invalid("type", "placement_auto_graded_only");
        }
    }

    /** WRITING/SPEAKING khi là câu giáo viên chấm của đề đầu vào; null với mọi câu khác. */
    private static String placementSkill(QuestionBank bank, QuestionType type) {
        if (!bank.isPlacement()) {
            return null;
        }
        return type == QuestionType.WRITING ? WRITING : type == QuestionType.SPEAKING ? SPEAKING : null;
    }

    private static String skillOf(QuestionBank bank, QuestionType type, String requested) {
        String manual = placementSkill(bank, type);
        return manual != null ? manual : requested;
    }

    /** Đề đầu vào chỉ nhận câu nói tự do: khách không ghi âm, không video, audio, phản xạ (16.1). */
    private static void requirePlainSpeaking(QuestionBank bank, QuestionType type, String variant) {
        if (variant != null && SPEAKING.equals(placementSkill(bank, type))) {
            throw ApiException.invalid("variant", "placement_speaking_variant");
        }
    }

    private QuestionDetail one(Question q) {
        return details.of(List.of(q)).get(0);
    }

    private Question find(long id) {
        var question = questions.findById(id)
                .orElseThrow(() -> ApiException.of(HttpStatus.NOT_FOUND, "question_not_found"));
        access.lockBank(question.getBankId(), "question_not_found");
        return question;
    }

    private static QuestionType parseType(String raw) {
        try {
            return QuestionType.valueOf(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.invalid("type", "question_type_invalid");
        }
    }

    private static String variantOf(JsonNode node) {
        if (node.isNull()) {
            return null;
        }
        if (!node.isTextual()) {
            throw ApiException.invalid("variant", "variant_code_invalid");
        }
        return node.textValue();
    }

    /** Thiếu scoring (CHOICE_MANY, GAP_FILL, MATCH) chấm như PARTIAL (D-202), nên không tính là đổi cách chấm. */
    private static JsonNode gradingPayload(QuestionType type, JsonNode payload) {
        if ((type == QuestionType.GAP_FILL || type == QuestionType.MATCH) && payload != null && payload.isObject() && !payload.has("scoring")) {
            return ((com.fasterxml.jackson.databind.node.ObjectNode) payload.deepCopy()).put("scoring", "PARTIAL");
        }
        if (type != QuestionType.CHOICE_MANY) {
            return payload;
        }
        JsonNode s = payload == null ? null : payload.get("scoring");
        return s == null || s.isNull() ? JsonNodeFactory.instance.textNode("PARTIAL") : s;
    }

    /** D-202: chuyển câu chọn đã có bài nộp giữa nhóm có video và không có video đổi nghĩa quiz, nên bị chặn. */
    private void requireQuizScopeUnchanged(long id, Question q, Long newGroup) {
        if (!q.getType().usesChoices() || Objects.equals(q.getGroupId(), newGroup) || !answers.existsByQuestionId(id)) {
            return;
        }
        if (hasVideo(q.getGroupId()) != hasVideo(newGroup)) {
            throw ApiException.of(HttpStatus.CONFLICT, "has_submissions")
                    .message("has_submissions_group_move");
        }
    }

    private boolean hasVideo(Long groupId) {
        return groupId != null && groups.findById(groupId).filter(QuestionGroup::hasVideo).isPresent();
    }

    private Map<String, GrammarElement> elements() {
        return grammar.findAll().stream().collect(Collectors.toMap(GrammarElement::getCode, e -> e));
    }

    /** Mã không tồn tại là 400. */
    private static Set<Long> tagIds(List<String> codes, Map<String, GrammarElement> elements) {
        Set<Long> ids = new HashSet<>();
        for (String code : codes == null ? List.<String>of() : codes) {
            GrammarElement e = elements.get(code);
            if (e == null) {
                throw ApiException.invalid("grammarElementCodes", "grammar_code_unknown", code);
            }
            ids.add(e.getId());
        }
        return ids;
    }

    private void replaceTags(long questionId, Set<Long> wanted) {
        Set<Long> current = tags.findByQuestionIdIn(List.of(questionId)).stream().map(QuestionTag::getGrammarElementId)
                .collect(Collectors.toSet());
        if (!current.equals(wanted)) {
            tags.deleteByQuestionId(questionId);
            tags.flush();
            saveTags(questionId, wanted);
        }
    }

    private void saveTags(long questionId, Set<Long> ids) {
        tags.saveAll(ids.stream().map(g -> new QuestionTag(questionId, g)).toList());
    }

    /** Đã có bài nộp: không đổi dạng; câu trắc nghiệm không được bỏ nhãn đang có (student_answers lưu choiceId). */
    private void requireUnlocked(long id, Question q, QuestionType newType, List<ChoiceDraft> wanted, List<QuestionChoice> old) {
        // Một truy vấn "đã dùng" chung với nhập hàng loạt (QuestionRepository.usedQuestionIds): gồm cả phiên viết/nói, bài giao...
        if (newType != q.getType() && !questions.usedQuestionIds(List.of(id)).isEmpty()) {
            throw ApiException.of(HttpStatus.CONFLICT, "has_submissions")
                    .message("has_submissions_type");
        }
        if (!answers.existsByQuestionId(id)) {
            return;
        }
        Set<String> kept = wanted.stream().map(c -> c.label().strip()).collect(Collectors.toSet());
        if (old.stream().anyMatch(c -> !kept.contains(c.getLabel()))) {
            throw ApiException.of(HttpStatus.CONFLICT, "has_submissions")
                    .message("has_submissions_choice");
        }
    }

    /** Cập nhật tại chỗ theo nhãn để id lựa chọn không đổi; nhãn mới thì thêm, nhãn vắng mặt thì xóa. */
    private void syncChoices(long questionId, List<ChoiceDraft> wanted, List<QuestionChoice> old) {
        Map<String, QuestionChoice> byLabel = old.stream().collect(Collectors.toMap(QuestionChoice::getLabel, c -> c, (a, b) -> a));
        Set<String> kept = new HashSet<>();
        List<QuestionChoice> added = new java.util.ArrayList<>();
        for (ChoiceDraft d : wanted) {
            String label = d.label().strip();
            kept.add(label);
            QuestionChoice existing = byLabel.get(label);
            if (existing == null) {
                added.add(new QuestionChoice(questionId, label, d.content(), d.contentHtml(), d.correct(), d.explanation()));
            } else {
                existing.update(d.content(), d.contentHtml(), d.correct(), d.explanation());
            }
        }
        choices.deleteAll(old.stream().filter(c -> !kept.contains(c.getLabel())).toList());
        choices.saveAll(added);
    }

    private void saveChoices(long questionId, List<ChoiceDraft> drafts) {
        choices.saveAll(drafts.stream()
                .map(c -> new QuestionChoice(questionId, c.label().strip(), c.content(), c.contentHtml(), c.correct(), c.explanation()))
                .toList());
    }

    private List<ChoiceDraft> drafts(List<ChoiceInput> in, Set<Long> assets) {
        List<ChoiceInput> rows = in == null ? List.of() : in;
        List<ChoiceDraft> out = new java.util.ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            ChoiceInput c = rows.get(i);
            String at = "choices[" + i + "].content";
            Text t;
            if (c.contentHtml() != null) {
                var s = rich.sanitizeChoice(at, c.contentHtml(), CHOICE_TEXT_MAX, media.maxImagesPerChoice());
                assets.addAll(s.assetIds());
                t = new Text(s.text(), s.html());
            } else {
                t = text(at, at, c.content(), null, CHOICE_TEXT_MAX, assets);
            }
            out.add(new ChoiceDraft(c.label(), t.plain(), t.html(), Boolean.TRUE.equals(c.isCorrect()), c.explanation()));
        }
        return out;
    }

    /** Chữ thuần + HTML đã làm sạch (null nếu người soạn chỉ gửi chữ thuần). */
    private record Text(String plain, String html) {}

    /** Có html: làm sạch và suy chữ thuần từ đó (D-133). Không có: bắt buộc chữ thuần, không HTML. */
    private Text text(String htmlField, String plainField, String plain, String html, int max, Set<Long> assets) {
        if (html != null) {
            var s = rich.sanitizeRequiringText(htmlField, html, max);
            assets.addAll(s.assetIds());
            return new Text(s.text(), s.html());
        }
        if (plain == null || plain.isBlank()) {
            throw ApiException.invalid(plainField, "not_blank");
        }
        return new Text(plain.strip(), null);
    }

    private void requireGroupInBank(Long groupId, long bankId) {
        if (groupId != null && groups.findById(groupId).filter(g -> g.getBankId() == bankId).isEmpty()) {
            throw ApiException.invalid("groupId", "group_not_in_bank");
        }
    }

    /** JSON null = bỏ khỏi nhóm; số = chuyển nhóm. */
    private Long groupIdOf(JsonNode node, long bankId) {
        if (node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber()) {
            throw ApiException.invalid("groupId", "number_or_null");
        }
        requireGroupInBank(node.asLong(), bankId);
        return node.asLong();
    }

    private static List<ChoiceDraft> draftsOf(List<QuestionChoice> rows) {
        return rows.stream()
                .map(c -> new ChoiceDraft(c.getLabel(), c.getContent(), c.getContentHtml(), c.isCorrect(), c.getExplanation())).toList();
    }

    /** So sánh không phụ thuộc thứ tự gửi lên. */
    static boolean sameChoices(List<ChoiceDraft> wanted, List<QuestionChoice> current) {
        return sameChoices(wanted, current, false);
    }

    /** ignoreDisplay: bỏ qua data-size/data-pos của ảnh, chỉ so phần ảnh hưởng nội dung/đáp án. */
    static boolean sameChoices(List<ChoiceDraft> wanted, List<QuestionChoice> current, boolean ignoreDisplay) {
        Comparator<ChoiceDraft> byLabel = Comparator.comparing(c -> c.label().strip());
        java.util.function.UnaryOperator<String> html = ignoreDisplay ? RichText::withoutDisplayAttrs : h -> h;
        return wanted.stream().map(c -> new ChoiceDraft(c.label().strip(), c.content(), html.apply(c.contentHtml()), c.correct(), c.explanation()))
                .sorted(byLabel)
                .toList().equals(draftsOf(current).stream()
                        .map(c -> new ChoiceDraft(c.label(), c.content(), html.apply(c.contentHtml()), c.correct(), c.explanation()))
                        .sorted(byLabel).toList());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
