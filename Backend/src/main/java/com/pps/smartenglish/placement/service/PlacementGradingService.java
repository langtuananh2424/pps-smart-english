package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradeInput;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingDetail;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingQuestion;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingRow;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.GradingWriting;
import com.pps.smartenglish.placement.dto.AdminPlacementLiveDtos.Holder;
import com.pps.smartenglish.placement.dto.PlacementDtos.SkillResult;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.WritingAnswer;
import com.pps.smartenglish.placement.repository.AdminPlacementGradingRepository;
import com.pps.smartenglish.placement.repository.AdminPlacementGradingRepository.Row;
import com.pps.smartenglish.placement.repository.PlacementAttemptRepository;
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.profile.api.ProfileReader;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.web.CursorPage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Chấm Viết đầu vào (15.4): nhận bài, nhả bài, lưu điểm. Mọi thay đổi khóa dòng lượt nên hai người không cùng giữ một bài. */
@Service
public class PlacementGradingService {

    private static final Set<String> STATUSES = Set.of("WAITING", "CLAIMED", "GRADED");
    private static final BigDecimal MAX_BAND = BigDecimal.valueOf(9);
    private static final Duration MEDIA_TTL = Duration.ofHours(1);

    private final AdminPlacementGradingRepository rows;
    private final PlacementAttemptRepository attempts;
    private final PlacementManualGradeRepository grades;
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
                            PlacementManualGradeRepository grades, BankReader banks, QuestionLoader loader, PlacementContent content,
                            PlacementGroups groups, ProfileReader profiles, PermissionService permissions, AuditRecorder audit, ObjectMapper mapper,
                            Clock clock) {
        this.rows = rows;
        this.attempts = attempts;
        this.grades = grades;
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
    public CursorPage<GradingRow> list(long userId, String sessionId, String status, String page, String limit) {
        Long session = AdminPlacementResultService.optionalId("sessionId", sessionId);
        String state = status == null || status.isBlank() ? null : status;
        if (state != null && !STATUSES.contains(state)) {
            throw ApiException.invalid("status", "placement_grading_status_invalid");
        }
        var at = AdminPages.of(page, limit);
        var found = rows.search(session, state, at.size(), at.offset());
        var titles = banks.placementBanks(found.stream().map(Row::testId).distinct().toList());
        Map<Long, Holder> holders = new HashMap<>();
        var data = found.stream().map(r -> new GradingRow(r.attemptId(), r.fullName(), VnPhone.mask(r.phone()),
                titles.get(r.testId()).title(), r.sessionId(), r.sessionStartsAt(), r.submittedAt(),
                r.graderId() == null ? null : holders.computeIfAbsent(r.graderId(), this::holder),
                Objects.equals(r.graderId(), userId), r.band(), r.gradedAt())).toList();
        return new CursorPage<>(data, null, rows.count(session, state));
    }

    @Transactional(readOnly = true)
    public GradingDetail detail(long userId, long attemptId) {
        var r = rows.find(attemptId).orElseThrow(PlacementAccess::notFound);
        var a = attempts.findById(attemptId).orElseThrow(PlacementAccess::notFound);
        boolean mine = Objects.equals(r.graderId(), userId);
        boolean canRelease = r.graderId() != null && (mine || permissions.has(userId, "rbac.manage"));
        return new GradingDetail(r.attemptId(), r.fullName(), VnPhone.mask(r.phone()),
                banks.placementBanks(List.of(r.testId())).get(r.testId()).title(), r.sessionId(), r.sessionStartsAt(), r.submittedAt(),
                r.graderId() == null ? null : holder(r.graderId()), mine, r.band(), r.gradedAt(), r.phone(), autoSkills(a),
                writing(a), r.comment(), mine, canRelease);
    }

    @Transactional
    public GradingDetail claim(long userId, long attemptId) {
        var grade = lockGrade(attemptId);
        if (grade.getGraderId() != null && !grade.getGraderId().equals(userId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_grade_claimed");
        }
        if (grade.getGraderId() == null) {
            grade.claim(userId, Instant.now(clock));
            grades.saveAndFlush(grade);
            audit.record("PLACEMENT_GRADE_CLAIM", "PLACEMENT_ATTEMPT", attemptId, null, Map.of("graderId", userId));
        }
        return detail(userId, attemptId);
    }

    /** Người giữ tự nhả; rbac.manage gỡ được của người khác. */
    @Transactional
    public GradingDetail release(long userId, long attemptId) {
        var grade = lockGrade(attemptId);
        Long holder = grade.getGraderId();
        if (holder != null) {
            if (!holder.equals(userId) && !permissions.has(userId, "rbac.manage")) {
                throw ApiException.of(HttpStatus.FORBIDDEN, "forbidden");
            }
            grade.release();
            grades.saveAndFlush(grade);
            audit.record("PLACEMENT_GRADE_RELEASE", "PLACEMENT_ATTEMPT", attemptId, Map.of("graderId", holder), null);
        }
        return detail(userId, attemptId);
    }

    /** Sửa điểm sau khi gửi được; band tổng tính lại và nhật ký giữ giá trị cũ, mới (FR-ADM-05). */
    @Transactional
    public GradingDetail grade(long userId, long attemptId, GradeInput req) {
        BigDecimal band = req.band();
        if (band.signum() < 0 || band.compareTo(MAX_BAND) > 0) {
            throw ApiException.invalid("band", "placement_band_range");
        }
        if (band.multiply(BigDecimal.valueOf(2)).stripTrailingZeros().scale() > 0) {
            throw ApiException.invalid("band", "band_half_step");
        }
        var a = attempts.lockById(attemptId).orElseThrow(PlacementAccess::notFound);
        var grade = grade(attemptId);
        if (!Objects.equals(grade.getGraderId(), userId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_grade_not_holder");
        }
        var before = snapshot(grade);
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().replace("\u0000", "");
        grade.grade(band.setScale(1, RoundingMode.UNNECESSARY), comment, userId, Instant.now(clock));
        grades.saveAndFlush(grade);
        List<BigDecimal> bands = new ArrayList<>(autoSkills(a).values().stream().map(SkillResult::band).filter(Objects::nonNull).toList());
        bands.add(grade.getBand());
        a.overall(Bands.overall(bands));
        attempts.saveAndFlush(a);
        audit.record("PLACEMENT_GRADE", "PLACEMENT_ATTEMPT", attemptId, before, snapshot(grade));
        return detail(userId, attemptId);
    }

    private static Map<String, Object> snapshot(PlacementManualGrade grade) {
        var out = new LinkedHashMap<String, Object>();
        out.put("band", grade.getBand());
        out.put("comment", grade.getComment());
        return out;
    }

    /** Thứ tự khóa: lượt rồi điểm. Chỉ bài đã nộp Viết mới có dòng điểm. */
    private PlacementManualGrade lockGrade(long attemptId) {
        attempts.lockById(attemptId).orElseThrow(PlacementAccess::notFound);
        return grade(attemptId);
    }

    private PlacementManualGrade grade(long attemptId) {
        return grades.findByAttemptIdAndSkill(attemptId, PlacementManualGrade.WRITING).orElseThrow(PlacementAccess::notFound);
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
    private GradingWriting writing(PlacementAttempt a) {
        var texts = Stream.ofNullable(a.getWritingAnswers())
                .flatMap(json -> mapper.convertValue(json, new TypeReference<List<WritingAnswer>>() {}).stream())
                .collect(Collectors.toMap(WritingAnswer::questionId, WritingAnswer::text));
        var set = PlacementParts.writing(loader.loadForHistory(a.getBankId(), texts.keySet()));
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
