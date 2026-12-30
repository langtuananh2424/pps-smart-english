package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.domain.PlacementStep;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradeInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingDetail;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingQuestion;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingRow;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingSpeaking;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingWriting;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.Holder;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingAnswer;
import com.pps.smartenglish.placement.repository.AdminPlacementGradingRepository;
import com.pps.smartenglish.placement.repository.AdminPlacementGradingRepository.Filter;
import com.pps.smartenglish.placement.repository.AdminPlacementGradingRepository.Row;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementLinkRepository;
import com.pps.smartenglish.placement.repository.PlacementStepRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.profile.api.ProfileReader;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chấm Viết và Nói đầu vào (17.5): nhận bài, nhả bài, lưu điểm. Mỗi kỹ năng có người giữ riêng. Lưu band Nói thì phần
 * Nói của lượt tự xong. Mọi thay đổi khóa dòng lượt (thứ tự khóa: lượt rồi điểm) nên hai người không cùng giữ một bài.
 */
@Service
public class PlacementGradingService {

    private static final Set<String> STATUSES = Set.of("WAITING", "CLAIMED", "GRADED");
    private static final Set<String> SKILLS = Set.of(PlacementManualGrade.WRITING, PlacementManualGrade.SPEAKING);
    private static final Duration MEDIA_TTL = Duration.ofHours(1);

    private final AdminPlacementGradingRepository rows;
    private final PlacementAttemptRepository attempts;
    private final PlacementManualGradeRepository grades;
    private final PlacementStepRepository steps;
    private final PlacementLinkRepository links;
    private final PlacementProgress progress;
    private final PlacementScales scales;
    private final BankReader banks;
    private final QuestionLoader loader;
    private final PlacementContent content;
    private final PlacementGroups groups;
    private final ProfileReader profiles;
    private final PermissionService permissions;
    private final AuditRecorder audit;
    private final ObjectMapper mapper;
    private final Clock clock;

    PlacementGradingService(AdminPlacementGradingRepository rows, PlacementAttemptRepository attempts,
                            PlacementManualGradeRepository grades, PlacementStepRepository steps, PlacementLinkRepository links,
                            PlacementProgress progress, PlacementScales scales, BankReader banks, QuestionLoader loader, PlacementContent content,
                            PlacementGroups groups, ProfileReader profiles, PermissionService permissions, AuditRecorder audit,
                            ObjectMapper mapper, Clock clock) {
        this.rows = rows;
        this.attempts = attempts;
        this.grades = grades;
        this.steps = steps;
        this.links = links;
        this.progress = progress;
        this.scales = scales;
        this.banks = banks;
        this.loader = loader;
        this.content = content;
        this.groups = groups;
        this.profiles = profiles;
        this.permissions = permissions;
        this.audit = audit;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CursorPage<GradingRow> list(long userId, String sessionId, String skill, String status, String page, String limit) {
        var filter = new Filter(AdminPlacementResultService.optionalId("sessionId", sessionId),
                optional("skill", skill, SKILLS, "placement_grading_skill_invalid"),
                optional("status", status, STATUSES, "placement_grading_status_invalid"));
        var at = AdminPages.of(page, limit);
        var found = rows.search(filter, at.size(), at.offset());
        var titles = banks.placementBanks(found.stream().map(Row::testId).distinct().toList());
        Map<Long, Holder> holders = new HashMap<>();
        var data = found.stream().map(r -> new GradingRow(r.attemptId(), r.skill(), r.fullName(), VnPhone.mask(r.phone()),
                titles.get(r.testId()).title(), r.sessionId(), r.sessionName(), r.submittedAt(),
                r.graderId() == null ? null : holders.computeIfAbsent(r.graderId(), this::holder),
                Objects.equals(r.graderId(), userId), r.band(), r.gradedAt(), r.inRoom(),
                titles.get(r.testId()).kind(), r.percent(), r.level())).toList();
        return new CursorPage<>(data, null, rows.count(filter));
    }

    private static String optional(String field, String raw, Set<String> allowed, String code) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        if (!allowed.contains(raw)) {
            throw ApiException.invalid(field, code);
        }
        return raw;
    }

    /** Lượt có ít nhất một phần đã vào hàng chấm. */
    @Transactional(readOnly = true)
    public GradingDetail detail(long userId, long attemptId) {
        var a = attempts.findById(attemptId).filter(PlacementAttempt::isStepped).orElseThrow(PlacementAccess::notFound);
        var bySkill = grades.findByAttemptIdIn(List.of(attemptId)).stream()
                .collect(Collectors.toMap(PlacementManualGrade::getSkill, Function.identity()));
        if (bySkill.isEmpty()) {
            throw PlacementAccess.notFound();
        }
        var all = progress.steps(attemptId);
        var link = a.getLinkId() == null ? null : links.findById(a.getLinkId()).orElse(null);
        var writingGrade = bySkill.get(PlacementManualGrade.WRITING);
        var written = step(all, PlacementManualGrade.WRITING).filter(PlacementStep::finished).orElse(null);
        Long holderId = writingGrade == null ? null : writingGrade.getGraderId();
        boolean mine = Objects.equals(holderId, userId);
        var speakingGrade = bySkill.get(PlacementManualGrade.SPEAKING);
        var bank = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId());
        return new GradingDetail(a.getId(), a.getFullName(), VnPhone.mask(a.getPhone()), bank.title(), a.getLinkId(),
                link == null ? null : link.getName(), written == null ? null : written.getFinishedAt(),
                holderId == null ? null : holder(holderId), mine, writingGrade == null ? null : writingGrade.getBand(),
                writingGrade == null ? null : writingGrade.getGradedAt(), a.getPhone(), autoSkills(a),
                written == null ? null : writing(a, written), writingGrade == null ? null : writingGrade.getComment(), mine,
                canRelease(userId, holderId), speakingGrade == null ? null : speaking(userId, a, all, speakingGrade, link), bank.kind(),
                writingGrade == null ? null : writingGrade.getPercent(), writingGrade == null ? null : writingGrade.getLevel());
    }

    private static Optional<PlacementStep> step(List<PlacementStep> all, String skill) {
        return all.stream().filter(s -> skill.equals(s.getSkill())).findFirst();
    }

    private boolean canRelease(long userId, Long holderId) {
        return holderId != null && (holderId.equals(userId) || permissions.has(userId, "rbac.manage"));
    }

    private GradingSpeaking speaking(long userId, PlacementAttempt a, List<PlacementStep> all, PlacementManualGrade grade,
                                     PlacementLink link) {
        boolean mine = Objects.equals(grade.getGraderId(), userId);
        var current = PlacementStage.current(all);
        var set = PlacementParts.of(loader.load(a.getBankId()), PlacementManualGrade.SPEAKING);
        return new GradingSpeaking(content.questions(set, MEDIA_TTL, a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), MEDIA_TTL.toSeconds()), set.questions()),
                grade.getGraderId() == null ? null : holder(grade.getGraderId()), mine, mine,
                canRelease(userId, grade.getGraderId()), grade.getBand(), grade.getComment(), grade.getGradedAt(),
                link == null ? null : link.getRoomUrl(), current != null && PlacementManualGrade.SPEAKING.equals(current.getSkill()),
                grade.getPercent(), grade.getLevel());
    }

    @Transactional
    public GradingDetail claim(long userId, long attemptId, String skill) {
        lock(attemptId);
        take(userId, grade(attemptId, skill));
        return detail(userId, attemptId);
    }

    /** Nhận bài nếu chưa ai giữ. Người gọi đang giữ khóa lượt. */
    private void take(long userId, PlacementManualGrade grade) {
        if (grade.getGraderId() != null && !grade.getGraderId().equals(userId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_grade_claimed");
        }
        if (grade.getGraderId() == null) {
            grade.claim(userId, Instant.now(clock));
            grades.saveAndFlush(grade);
            audit.record("PLACEMENT_GRADE_CLAIM", "PLACEMENT_ATTEMPT", grade.getAttemptId(), null,
                    Map.of("graderId", userId, "skill", grade.getSkill()));
        }
    }

    /** Người giữ tự nhả; rbac.manage gỡ được của người khác. */
    @Transactional
    public GradingDetail release(long userId, long attemptId, String skill) {
        lock(attemptId);
        var grade = grade(attemptId, skill);
        Long holder = grade.getGraderId();
        if (holder != null) {
            if (!canRelease(userId, holder)) {
                throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
            }
            grade.release();
            grades.saveAndFlush(grade);
            audit.record("PLACEMENT_GRADE_RELEASE", "PLACEMENT_ATTEMPT", attemptId, Map.of("graderId", holder, "skill", skill), null);
        }
        return detail(userId, attemptId);
    }

    /** Sửa điểm sau khi gửi được; band tổng tính lại và nhật ký giữ giá trị cũ, mới (FR-ADM-05). */
    @Transactional
    public GradingDetail grade(long userId, long attemptId, String skill, GradeInput req) {
        var a = lock(attemptId);
        var kind = banks.placementBanks(List.of(a.getBankId())).get(a.getBankId()).kind();
        var score = scales.require(kind).manual(a.getBankId(), skill, req);
        var grade = grade(attemptId, skill);
        if (!Objects.equals(grade.getGraderId(), userId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_grade_not_holder");
        }
        var before = snapshot(grade);
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().replace("\u0000", "");
        Instant now = Instant.now(clock);
        grade.grade(score.band(), score.percent(), score.level(), comment, userId, now);
        grades.saveAndFlush(grade);
        if (PlacementManualGrade.SPEAKING.equals(skill)) {
            // khách đang ở phần Nói hoặc đã hoãn: có điểm là phần Nói xong
            step(progress.steps(attemptId), skill).filter(s -> !s.finished()).ifPresent(s -> {
                s.finish(now, null);
                steps.saveAndFlush(s);
            });
        }
        progress.advance(a, now);
        audit.record("PLACEMENT_GRADE", "PLACEMENT_ATTEMPT", attemptId, before, snapshot(grade));
        return detail(userId, attemptId);
    }

    private static Map<String, Object> snapshot(PlacementManualGrade grade) {
        var out = new LinkedHashMap<String, Object>();
        out.put("skill", grade.getSkill());
        out.put("band", grade.getBand());
        out.put("percent", grade.getPercent());
        out.put("level", grade.getLevel());
        out.put("comment", grade.getComment());
        return out;
    }

    private PlacementAttempt lock(long attemptId) {
        return attempts.lockById(attemptId).orElseThrow(PlacementAccess::notFound);
    }

    /** Chỉ phần đã vào hàng chấm mới có dòng điểm. */
    private PlacementManualGrade grade(long attemptId, String skill) {
        return grades.findByAttemptIdAndSkill(attemptId, skill).orElseThrow(PlacementAccess::notFound);
    }

    private Holder holder(long userId) {
        return new Holder(userId, profiles.displayName(userId).orElse(null));
    }

    private Map<String, SkillResult> autoSkills(PlacementAttempt a) {
        return a.getSkillResults() == null ? Map.of()
                : mapper.convertValue(a.getSkillResults(), new TypeReference<Map<String, SkillResult>>() {});
    }

    private static int words(String text) {
        return text.isBlank() ? 0 : text.strip().split("(?U)\\s+").length;
    }

    /** Câu Viết còn hiệu lực cộng câu đã lưu trữ mà người làm đã trả lời, kèm nhóm chứa đề hay biểu đồ. */
    private GradingWriting writing(PlacementAttempt a, PlacementStep step) {
        var texts = Stream.ofNullable(step.getAnswers())
                .flatMap(json -> mapper.convertValue(json, new TypeReference<List<WritingAnswer>>() {}).stream())
                .collect(Collectors.toMap(WritingAnswer::questionId, WritingAnswer::text));
        var set = PlacementParts.of(loader.loadForHistory(a.getBankId(), texts.keySet()), PlacementManualGrade.WRITING);
        var questions = new ArrayList<>(content.questions(set, MEDIA_TTL, a.getId()).stream().map(q -> {
            String text = texts.getOrDefault(q.id(), "");
            return new GradingQuestion(q.id(), q.groupId(), q.instruction(), q.prompt(), q.promptHtml(), q.payload(), q.media(), text, words(text));
        }).toList());
        // câu đã bị xóa khỏi đề: vẫn đưa bài viết cho giáo viên, đề để trống
        var shown = questions.stream().map(GradingQuestion::id).collect(Collectors.toSet());
        texts.forEach((id, text) -> {
            if (!shown.contains(id) && !text.isBlank()) {
                questions.add(new GradingQuestion(id, null, null, "", null, null, List.of(), text, words(text)));
            }
        });
        return new GradingWriting(questions, PlacementParts.groups(groups.of(a.getBankId(), MEDIA_TTL.toSeconds()), set.questions()));
    }
}
