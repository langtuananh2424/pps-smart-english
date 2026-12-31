package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.Assignment;
import com.pps.smartenglish.classroom.domain.GradeOverride;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.GradeRequest;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.GradeView;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.MyResult;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.ProgressRow;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.classroom.repository.GradeOverrideRepository;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.config.AfterCommit;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.SqlTimes;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-ASG-03, FR-ASG-04: theo dõi từng bài (đã nộp, chưa nộp, nộp trễ, điểm) và điểm, nhận xét của giáo viên. Điểm AI hiện ngay
 * (D-113); mỗi lần giáo viên sửa là một dòng grade_overrides mới, điểm cuối là dòng mới nhất có điểm.
 */
@Service
public class AssignmentProgressService {

    public static final String NOT_SUBMITTED = "NOT_SUBMITTED";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String LATE = "LATE";
    public static final String OVERDUE = "OVERDUE";
    /** D-177: đã nộp nhưng chưa có lượt đạt (bộ có Video từ nối hoặc Video phản xạ); chưa tính là xong. */
    public static final String NOT_PASSED = "NOT_PASSED";
    /** Như NOT_PASSED nhưng lượt nộp sau hạn (không mất thông tin nộp trễ). */
    public static final String LATE_NOT_PASSED = "LATE_NOT_PASSED";

    private final AssignmentService assignmentService;
    private final AssignmentRepository assignments;
    private final GradeOverrideRepository overrides;
    private final AiAssignmentSubmissions aiSubmissions;
    private final ClassAccess access;
    private final ClassService classes;
    private final com.pps.smartenglish.classroom.repository.ClassRepository classRepo;
    private final NotificationService notifications;
    private final AuditRecorder audit;
    private final com.pps.smartenglish.exercise.listening.ForcedAssignmentProgress forced;
    private final com.pps.smartenglish.ai.service.AttemptResultGate gate;
    private final com.pps.smartenglish.exercise.repository.StudentAttemptRepository attempts;
    private final VideoAssignmentPass videoPass;

    AssignmentProgressService(AssignmentService assignmentService, AssignmentRepository assignments, GradeOverrideRepository overrides,
                              AiAssignmentSubmissions aiSubmissions, ClassAccess access, ClassService classes, com.pps.smartenglish.classroom.repository.ClassRepository classRepo,
                              NotificationService notifications, AuditRecorder audit,
                              com.pps.smartenglish.exercise.listening.ForcedAssignmentProgress forced,
                              com.pps.smartenglish.ai.service.AttemptResultGate gate,
                              com.pps.smartenglish.exercise.repository.StudentAttemptRepository attempts,
                              VideoAssignmentPass videoPass) {
        this.videoPass = videoPass;
        this.attempts = attempts;
        this.gate = gate;
        this.forced = forced;
        this.assignmentService = assignmentService;
        this.assignments = assignments;
        this.overrides = overrides;
        this.aiSubmissions = aiSubmissions;
        this.access = access;
        this.classes = classes;
        this.classRepo = classRepo;
        this.notifications = notifications;
        this.audit = audit;
    }

    /** Trạng thái theo hạn: đã nộp thì SUBMITTED hoặc LATE (nộp sau hạn, D-121); chưa nộp thì NOT_SUBMITTED hoặc OVERDUE. */
    static String status(Instant due, Instant submittedAt, Instant now) {
        if (submittedAt != null) {
            return submittedAt.isAfter(due) ? LATE : SUBMITTED;
        }
        return now.isAfter(due) ? OVERDUE : NOT_SUBMITTED;
    }

    /** Như status nhưng bộ cần lượt đạt (D-177): đã nộp mà chưa đạt thì NOT_PASSED. */
    static String status(Instant due, Instant submittedAt, Instant now, boolean notPassed) {
        if (submittedAt != null && notPassed) {
            return submittedAt.isAfter(due) ? LATE_NOT_PASSED : NOT_PASSED;
        }
        return status(due, submittedAt, now);
    }

    @Transactional(readOnly = true)
    public List<ProgressRow> progress(long callerId, long classId, long assignmentId) {
        access.requireStaff(callerId, classId);
        return rows(assignmentService.require(classId, assignmentId));
    }

    /** Tiến độ từng người nhận của một bài, không kiểm quyền: người gọi đã kiểm. */
    List<ProgressRow> rows(Assignment a) {
        return rows(List.of(a)).get(a.getId());
    }

    /** Như rows cho nhiều bài giao, theo id bài; số truy vấn không phụ thuộc số bài. */
    Map<Long, List<ProgressRow>> rows(Collection<Assignment> all) {
        Map<Long, List<ProgressRow>> out = new HashMap<>();
        all.forEach(a -> out.put(a.getId(), new ArrayList<>()));
        if (all.isEmpty()) {
            return out;
        }
        Map<Long, List<Object[]>> byAssignment = new HashMap<>();
        assignments.progress(all.stream().map(Assignment::getId).toList())
                .forEach(r -> byAssignment.computeIfAbsent(((Number) r[7]).longValue(), k -> new ArrayList<>()).add(r));
        // bài giao Viết/Nói: query trên không có lượt làm bài nào, bài nộp lấy từ phiên viết và lượt nói
        var ai = aiSubmissions.latestByUser(all.stream().filter(Assignment::isAiQuestion).toList());
        // D-177: bộ có Video: mỗi học viên lấy lượt đạt (hoặc lượt mới nhất), không phải lượt đầu
        var picks = videoPass.byUser(videoPass.tracked(all));
        // D-143: tiến độ Nghe ép chỉ dựng cho bài giao đã chốt Nghe ép lúc giao
        var forcedProgress = forced.byUser(all.stream().filter(Assignment::isForcedListening)
                .collect(Collectors.toMap(Assignment::getId, Assignment::getBankId)));
        Map<Long, List<AssignmentSubmission>> subs = new HashMap<>();
        Map<String, List<Long>> submittedByType = new HashMap<>(); // id bài nộp trùng nhau giữa các loại, gom riêng từng loại
        for (Assignment a : all) {
            var picked = picks.getOrDefault(a.getId(), Map.of());
            var aiByUser = ai.getOrDefault(a.getId(), Map.of());
            var list = byAssignment.getOrDefault(a.getId(), List.of()).stream().map(r -> {
                long user = ((Number) r[0]).longValue();
                return a.isAiQuestion() ? aiByUser.get(user) : picked.containsKey(user) ? picked.get(user).asSubmission() : attempt(r);
            }).toList();
            subs.put(a.getId(), list);
            list.stream().filter(Objects::nonNull).forEach(x -> submittedByType.computeIfAbsent(type(a), k -> new ArrayList<>()).add(x.id()));
        }
        Map<String, Map<Long, Latest>> latest = new HashMap<>();
        submittedByType.forEach((type, ids) -> latest.put(type, latest(type, ids)));
        Instant now = classes.now();
        for (Assignment a : all) {
            var rows = byAssignment.getOrDefault(a.getId(), List.of());
            var picked = picks.getOrDefault(a.getId(), Map.of());
            var forcedByUser = forcedProgress.getOrDefault(a.getId(), Map.of());
            for (int i = 0; i < rows.size(); i++) {
                Object[] r = rows.get(i);
                AssignmentSubmission s = subs.get(a.getId()).get(i);
                Latest l = s == null ? null : latest.get(type(a)).get(s.id());
                boolean noScore = !a.isAiQuestion() && "COUNT_ONLY".equals(r[6]); // D-142: ẩn điểm theo result_mode của từng lượt
                BigDecimal fin = l != null && l.score != null ? l.score : s == null ? null : s.score();
                boolean notPassed = s != null && picked.containsKey(s.userId()) && picked.get(s.userId()).notPassed();
                out.get(a.getId()).add(new ProgressRow(((Number) r[0]).longValue(), (String) r[1],
                        status(a.getDueAt(), s == null ? null : s.submittedAt(), now, notPassed),
                        s == null ? null : s.id(), s == null ? null : s.submittedAt(), noScore || s == null ? null : s.score(),
                        noScore || s == null ? null : s.max(), noScore ? null : fin, l == null ? null : l.comment,
                        forcedByUser.get(((Number) r[0]).longValue())));
            }
        }
        return out;
    }

    /** Loại bài nộp của bài giao: WRITING, SPEAKING hoặc SET (lượt làm bài). */
    private static String type(Assignment a) {
        return a.isAiQuestion() ? a.getQuestionType() : "SET";
    }

    /** Dòng [user, tên, attempt id, nộp lúc, điểm máy, điểm tối đa] của AssignmentRepository.progress; null nếu chưa nộp. */
    private static AssignmentSubmission attempt(Object[] r) {
        return r[2] == null ? null : new AssignmentSubmission(((Number) r[0]).longValue(), ((Number) r[2]).longValue(),
                SqlTimes.instant(r[3]), (BigDecimal) r[4], r[5] == null ? null : ((Number) r[5]).intValue());
    }

    /** Kết quả của chính học viên: điểm AI hiện ngay, điểm và nhận xét của giáo viên khi có. */
    @Transactional(readOnly = true)
    public MyResult mine(long userId, long classId, long assignmentId) {
        Assignment a = assignmentService.require(classId, assignmentId);
        if (!assignments.isRecipientAnyStatus(assignmentId, userId)) { // D-153: bài đã hủy vẫn xem kết quả
            throw AssignmentService.notFound();
        }
        var pick = videoPass.tracked(a) ? videoPass.of(a, userId) : Optional.<VideoAssignmentPass.Pick>empty();
        var sub = pick.map(VideoAssignmentPass.Pick::asSubmission).or(() -> latestOf(a, userId));
        if (sub.isEmpty()) {
            return new MyResult(assignmentId, status(a.getDueAt(), null, classes.now()), null, null, null, null, null, null, null);
        }
        AssignmentSubmission r = sub.get();
        boolean notPassed = pick.map(VideoAssignmentPass.Pick::notPassed).orElse(false);
        Integer retriesLeft = pick.map(p -> videoPass.retriesLeft(p, a, classes.now())).orElse(null);
        Latest l = latest(type(a), List.of(r.id())).get(r.id());
        // D-142: lượt Nghe ép chỉ biết số câu đúng, không có điểm hệ thống; điểm giáo viên tự chấm (nếu có) vẫn hiện
        boolean noScore = !a.isAiQuestion() && assignments.resultModeOf(r.id()).contains("COUNT_ONLY");
        // D-147: bộ bài còn câu AI chưa chốt thì điểm hiện có chỉ là điểm tạm
        boolean grading = !a.isAiQuestion() && gate.sealed(r.id());
        BigDecimal aiScore = noScore || grading ? null : r.score();
        return new MyResult(assignmentId, status(a.getDueAt(), r.submittedAt(), classes.now(), notPassed), r.id(), r.submittedAt(), aiScore,
                noScore ? null : r.max(), l != null && l.score != null ? l.score : aiScore, l == null ? null : l.comment, retriesLeft);
    }

    /** Bài nộp mới nhất của một học viên cho bài giao. */
    Optional<AssignmentSubmission> latestOf(Assignment a, long userId) {
        if (a.isAiQuestion()) {
            return aiSubmissions.latestOf(a, userId);
        }
        return assignments.latestSubmitted(a.getId(), userId).stream().findFirst().map(r -> new AssignmentSubmission(userId,
                ((Number) r[0]).longValue(), SqlTimes.instant(r[1]), (BigDecimal) r[2], r[3] == null ? null : ((Number) r[3]).intValue()));
    }

    /** Bài nộp có id này của bài giao (lượt đã nộp, phiên viết hoặc lượt nói đã nộp). */
    private Optional<AssignmentSubmission> submission(Assignment a, long id) {
        if (a.isAiQuestion()) {
            return aiSubmissions.byId(a, id);
        }
        return assignments.submittedAttempt(id, a.getId()).stream().findFirst().map(r -> new AssignmentSubmission(((Number) r[1]).longValue(),
                ((Number) r[0]).longValue(), SqlTimes.instant(r[4]), (BigDecimal) r[2], r[3] == null ? null : ((Number) r[3]).intValue()));
    }

    /** Sửa điểm hoặc nhận xét của một lượt đã nộp: ghi dòng mới, giữ lịch sử, báo học viên. Điểm không vượt điểm tối đa của bài. */
    @Transactional
    public GradeView grade(long callerId, long classId, long assignmentId, long attemptId, GradeRequest req) {
        access.requireStaff(callerId, classId);
        Assignment a = assignmentService.require(classId, assignmentId);
        if (!a.isActive()) { // D-169: bài đã hủy chỉ đọc
            throw ApiException.of(HttpStatus.CONFLICT, "assignment_cancelled");
        }
        if (!a.isAiQuestion() && assignments.resultModeOf(attemptId).contains("COUNT_ONLY")) { // D-142: lượt Nghe ép không có điểm để sửa
            throw ApiException.of(HttpStatus.CONFLICT, "grade_not_supported");
        }
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().strip();
        if (req.score() == null && comment == null) {
            throw ApiException.invalid("score", "grade_score_or_comment");
        }
        AssignmentSubmission sub = submission(a, attemptId).orElseThrow(AssignmentProgressService::attemptNotFound);
        if (req.score() != null && sub.max() != null && req.score().compareTo(BigDecimal.valueOf(sub.max())) > 0) {
            throw ApiException.invalid("score", "score_over_max");
        }
        if (req.score() != null && Assignment.SPEAKING.equals(a.getQuestionType()) && !isBand(req.score())) { // D-170
            throw ApiException.invalid("score", "speaking_score_range");
        }
        var row = overrides.saveAndFlush(GradeOverride.of(a.getQuestionType(), attemptId, req.score(), comment, callerId, classes.now()));
        if (req.score() != null && !a.isAiQuestion()) { // D-166: điểm sửa thành điểm của lượt, Đạt/Chưa tính lại lúc đọc
            attempts.applyTeacherScore(attemptId, req.score());
        }
        AfterCommit.run(() -> notifications.assignmentGraded(sub.userId(), classId, assignmentId, row.getId()));
        var view = view(row);
        audit.record("ASSIGNMENT_GRADE", "CLASS", classId, null, view);
        return view;
    }

    private static boolean isBand(BigDecimal s) {
        return s.signum() >= 0 && s.compareTo(BigDecimal.valueOf(9)) <= 0 && s.multiply(BigDecimal.TWO).stripTrailingZeros().scale() <= 0;
    }

    private static ApiException attemptNotFound() {
        return ApiException.of(HttpStatus.NOT_FOUND, "attempt_not_found").message("assignment_attempt_not_found");
    }

    @Transactional(readOnly = true)
    public List<GradeView> history(long callerId, long classId, long assignmentId, long attemptId) {
        access.requireStaff(callerId, classId);
        Assignment a = assignmentService.require(classId, assignmentId);
        submission(a, attemptId).orElseThrow(AssignmentProgressService::attemptNotFound);
        return overridesOf(type(a), List.of(attemptId)).stream().map(AssignmentProgressService::view).toList();
    }

    /** Các lần sửa của những bài nộp, cũ đến mới. */
    private List<GradeOverride> overridesOf(String type, List<Long> ids) {
        return switch (type) {
            case Assignment.WRITING -> overrides.findByWritingSessionIdInOrderByIdAsc(ids);
            case Assignment.SPEAKING -> overrides.findBySpeakingSubmissionIdInOrderByIdAsc(ids);
            default -> overrides.findByAttemptIdInOrderByIdAsc(ids);
        };
    }

    private record Latest(BigDecimal score, String comment) {}

    /** Điểm cuối và nhận xét cuối của từng lượt: dòng mới nhất có giá trị tương ứng. */
    private Map<Long, Latest> latest(String type, List<Long> attemptIds) {
        Map<Long, Latest> out = new HashMap<>();
        if (attemptIds.isEmpty()) {
            return out;
        }
        for (GradeOverride o : overridesOf(type, attemptIds)) { // cũ đến mới nên dòng sau ghi đè
            Latest old = out.get(o.getSubmissionId());
            out.put(o.getSubmissionId(), new Latest(o.getScore() != null ? o.getScore() : old == null ? null : old.score,
                    o.getComment() != null ? o.getComment() : old == null ? null : old.comment));
        }
        return out;
    }

    private static GradeView view(GradeOverride o) {
        return new GradeView(o.getId(), o.getSubmissionId(), o.getScore(), o.getComment(), o.getGradedBy(), o.getGradedAt());
    }
}
