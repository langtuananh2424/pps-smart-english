package com.pps.smartenglish.placement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.auth.service.PermissionService;
import com.pps.smartenglish.exercise.api.BankReader;
import com.pps.smartenglish.exercise.service.QuestionLoader;
import com.pps.smartenglish.placement.domain.PlacementAttempt;
import com.pps.smartenglish.placement.domain.PlacementManualGrade;
import com.pps.smartenglish.placement.domain.PlacementSession;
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
import com.pps.smartenglish.placement.repository.PlacementManualGradeRepository;
import com.pps.smartenglish.placement.repository.PlacementSessionRepository;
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

/**
 * Chấm Viết và Nói đầu vào (15.4, 16.4, 17): nhận bài, nhả bài, lưu điểm, duyệt, hẹn lại, mời thi và đánh vắng. Mỗi kỹ năng có người giữ riêng.
 * Mọi thay đổi khóa dòng lượt (thứ tự khóa: lượt, ca, điểm) nên hai người không cùng giữ một bài.
 */
@Service
public class PlacementGradingService {

    private static final Set<String> STATUSES = Set.of("WAITING", "CLAIMED", "GRADED", "ABSENT", "REQUESTED");
    private static final Set<String> SKILLS = Set.of(PlacementManualGrade.WRITING, PlacementManualGrade.SPEAKING);
    private static final BigDecimal MAX_BAND = BigDecimal.valueOf(9);
    private static final Duration MEDIA_TTL = Duration.ofHours(1);

    private final AdminPlacementGradingRepository rows;
    private final PlacementAttemptRepository attempts;
    private final PlacementManualGradeRepository grades;
    private final PlacementSessionRepository sessions;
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
                            PlacementManualGradeRepository grades, PlacementSessionRepository sessions,
                            BankReader banks, QuestionLoader loader, PlacementContent content,
                            PlacementGroups groups, ProfileReader profiles, PermissionService permissions, AuditRecorder audit, ObjectMapper mapper,
                            Clock clock) {
        this.rows = rows;
        this.attempts = attempts;
        this.grades = grades;
        this.sessions = sessions;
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
        Instant now = Instant.now(clock);
        var found = rows.search(filter, now, at.size(), at.offset());
        var titles = banks.placementBanks(found.stream().map(Row::testId).distinct().toList());
        Map<Long, Holder> holders = new HashMap<>();
        var data = found.stream().map(r -> new GradingRow(r.attemptId(), r.skill(), r.fullName(), VnPhone.mask(r.phone()),
                titles.get(r.testId()).title(), r.sessionId(), r.sessionStartsAt(), r.submittedAt(),
                r.graderId() == null ? null : holders.computeIfAbsent(r.graderId(), this::holder),
                Objects.equals(r.graderId(), userId), r.band(), r.gradedAt(), r.requestedAt())).toList();
        return new CursorPage<>(data, null, rows.count(filter, now));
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

    @Transactional(readOnly = true)
    public GradingDetail detail(long userId, long attemptId) {
        var r = rows.find(attemptId).orElseThrow(PlacementAccess::notFound);
        var a = attempts.findById(attemptId).orElseThrow(PlacementAccess::notFound);
        boolean mine = Objects.equals(r.graderId(), userId);
        var session = session(a); // ca của lượt là ca thi Nói
        return new GradingDetail(r.attemptId(), r.fullName(), VnPhone.mask(r.phone()),
                banks.placementBanks(List.of(r.testId())).get(r.testId()).title(), a.getSessionId(),
                session == null ? null : session.getStartsAt(), r.submittedAt(),
                r.graderId() == null ? null : holder(r.graderId()), mine, r.band(), r.gradedAt(), r.phone(), autoSkills(a),
                writing(a), r.comment(), mine, canRelease(userId, r.graderId()), a.hasSpeaking() ? speaking(userId, a) : null);
    }

    private boolean canRelease(long userId, Long holderId) {
        return holderId != null && (holderId.equals(userId) || permissions.has(userId, "rbac.manage"));
    }

    private GradingSpeaking speaking(long userId, PlacementAttempt a) {
        var grade = grade(a.getId(), PlacementManualGrade.SPEAKING);
        var session = session(a);
        boolean mine = Objects.equals(grade.getGraderId(), userId);
        boolean available = available(a, session, grade);
        var set = PlacementParts.speaking(loader.load(a.getBankId()));
        return new GradingSpeaking(content.questions(set, MEDIA_TTL, a.getId()),
                PlacementParts.groups(groups.of(a.getBankId(), MEDIA_TTL.toSeconds()), set.questions()),
                grade.getGraderId() == null ? null : holder(grade.getGraderId()), mine, mine && available,
                canRelease(userId, grade.getGraderId()), grade.getBand(), grade.getComment(), grade.getGradedAt(),
                a.getSpeakingInvitedAt(), a.getSpeakingRoomUrl(), a.getSessionId(), session == null ? null : session.getRoomUrl(), a.getSpeakingAbsentAt(),
                a.isSpeakingRetake(), available, pending(a, grade) ? a.getSpeakingRequestedAt() : null);
    }

    private PlacementSession session(PlacementAttempt a) {
        return a.getSessionId() == null ? null : sessions.findById(a.getSessionId()).orElse(null);
    }

    /** Đã có band thì sửa lúc nào cũng được; chưa có thì lượt phải đang ở chặng Nói. */
    private boolean available(PlacementAttempt a, PlacementSession session, PlacementManualGrade grade) {
        return grade.getBand() != null
                || PlacementStage.of(a, session, false, Instant.now(clock)).stage() == PlacementStage.SPEAKING;
    }

    private void requireOpen(PlacementAttempt a, PlacementManualGrade grade) {
        if (PlacementManualGrade.SPEAKING.equals(grade.getSkill()) && !available(a, session(a), grade)) {
            throw speakingClosed();
        }
    }

    private static ApiException speakingClosed() {
        return ApiException.of(HttpStatus.CONFLICT, "placement_speaking_closed");
    }

    @Transactional
    public GradingDetail claim(long userId, long attemptId, String skill) {
        var a = lock(attemptId);
        var grade = grade(attemptId, skill);
        if (PlacementManualGrade.SPEAKING.equals(skill) && a.getSpeakingAbsentAt() != null) {
            // bấm Vắng nhầm hoặc khách tới muộn: nhận lại là gỡ dấu vắng
            a.markSpeakingAbsent(null);
            attempts.saveAndFlush(a);
            audit.record("PLACEMENT_SPEAKING_ABSENT_UNDO", "PLACEMENT_ATTEMPT", attemptId, null, null);
        }
        requireOpen(a, grade);
        take(userId, grade);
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
        BigDecimal band = req.band();
        if (band.signum() < 0 || band.compareTo(MAX_BAND) > 0) {
            throw ApiException.invalid("band", "placement_band_range");
        }
        if (band.multiply(BigDecimal.valueOf(2)).stripTrailingZeros().scale() > 0) {
            throw ApiException.invalid("band", "band_half_step");
        }
        var a = lock(attemptId);
        var grade = heldBy(userId, attemptId, skill);
        requireOpen(a, grade);
        var before = snapshot(grade);
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().replace("\u0000", "");
        grade.grade(band.setScale(1, RoundingMode.UNNECESSARY), comment, userId, Instant.now(clock));
        grades.saveAndFlush(grade);
        a.overall(overall(a));
        if (PlacementManualGrade.SPEAKING.equals(skill)) {
            freeFutureSeat(a, Instant.now(clock));
        }
        attempts.saveAndFlush(a);
        audit.record("PLACEMENT_GRADE", "PLACEMENT_ATTEMPT", attemptId, before, snapshot(grade));
        return detail(userId, attemptId);
    }

    /** Duyệt người xin thi ngay (tự nhận bài) hoặc mời người tới ca; gọi lại để đổi link, rỗng = không kèm link. */
    @Transactional
    public GradingDetail invite(long userId, long attemptId, String roomUrl) {
        String url = RoomUrls.parse(roomUrl);
        var a = lock(attemptId);
        var grade = grade(attemptId, PlacementManualGrade.SPEAKING);
        if (pending(a, grade)) {
            take(userId, grade);
        }
        requireHolder(userId, grade);
        requireUngraded(a, grade);
        Instant now = Instant.now(clock);
        a.inviteSpeaking(now, url);
        freeFutureSeat(a, now);
        attempts.saveAndFlush(a);
        audit.record("PLACEMENT_SPEAKING_INVITE", "PLACEMENT_ATTEMPT", attemptId, null, Map.of("hasRoom", url != null));
        return detail(userId, attemptId);
    }

    /** Thi ngay rồi thì trả chỗ ở ca chưa tới giờ. */
    private void freeFutureSeat(PlacementAttempt a, Instant now) {
        var session = session(a);
        if (session != null && now.isBefore(session.getStartsAt())) {
            a.releaseSession();
        }
    }

    /** Hẹn ca khác: bỏ yêu cầu thi ngay, giữ ca đang có, nhả bài. */
    @Transactional
    public GradingDetail decline(long userId, long attemptId) {
        var a = lock(attemptId);
        var grade = grade(attemptId, PlacementManualGrade.SPEAKING);
        if (!pending(a, grade)) {
            throw speakingClosed();
        }
        take(userId, grade);
        a.declineSpeaking(Instant.now(clock));
        attempts.saveAndFlush(a);
        grade.release();
        grades.saveAndFlush(grade);
        audit.record("PLACEMENT_SPEAKING_DECLINE", "PLACEMENT_ATTEMPT", attemptId, null, null);
        return detail(userId, attemptId);
    }

    private static boolean pending(PlacementAttempt a, PlacementManualGrade speaking) {
        return a.speakingPending() && speaking.getBand() == null;
    }

    /** Đánh vắng xong thì tự nhả bài. */
    @Transactional
    public GradingDetail absent(long userId, long attemptId) {
        var a = lock(attemptId);
        var grade = heldBy(userId, attemptId, PlacementManualGrade.SPEAKING);
        requireUngraded(a, grade);
        a.markSpeakingAbsent(Instant.now(clock));
        attempts.saveAndFlush(a);
        grade.release();
        grades.saveAndFlush(grade);
        audit.record("PLACEMENT_SPEAKING_ABSENT", "PLACEMENT_ATTEMPT", attemptId, null, Map.of("sessionId", String.valueOf(a.getSessionId())));
        return detail(userId, attemptId);
    }

    private void requireUngraded(PlacementAttempt a, PlacementManualGrade grade) {
        if (grade.getBand() != null) {
            throw speakingClosed();
        }
        requireOpen(a, grade);
    }

    /** Chỗ duy nhất tính band tổng sau chấm tay: null tới khi đủ band mọi kỹ năng của lượt. */
    private BigDecimal overall(PlacementAttempt a) {
        var manual = PlacementResultService.manualSkills(grades.findByAttemptIdIn(List.of(a.getId())));
        if (!PlacementResultService.pendingSkills(a.hasWriting(), a.hasSpeaking(), manual).isEmpty()) {
            return null;
        }
        List<BigDecimal> bands = new ArrayList<>(autoSkills(a).values().stream().map(SkillResult::band).filter(Objects::nonNull).toList());
        manual.values().forEach(m -> bands.add(m.band()));
        return Bands.overall(bands);
    }

    private static Map<String, Object> snapshot(PlacementManualGrade grade) {
        var out = new LinkedHashMap<String, Object>();
        out.put("skill", grade.getSkill());
        out.put("band", grade.getBand());
        out.put("comment", grade.getComment());
        return out;
    }

    private PlacementAttempt lock(long attemptId) {
        return attempts.lockById(attemptId).orElseThrow(PlacementAccess::notFound);
    }

    /** Chỉ bài đã nộp Viết mới có dòng điểm. */
    private PlacementManualGrade grade(long attemptId, String skill) {
        return grades.findByAttemptIdAndSkill(attemptId, skill).orElseThrow(PlacementAccess::notFound);
    }

    private PlacementManualGrade heldBy(long userId, long attemptId, String skill) {
        var grade = grade(attemptId, skill);
        requireHolder(userId, grade);
        return grade;
    }

    private static void requireHolder(long userId, PlacementManualGrade grade) {
        if (!Objects.equals(grade.getGraderId(), userId)) {
            throw ApiException.of(HttpStatus.CONFLICT, "placement_grade_not_holder");
        }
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
