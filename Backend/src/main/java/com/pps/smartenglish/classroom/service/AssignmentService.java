package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.domain.Assignment;
import com.pps.smartenglish.classroom.domain.AssignmentTarget;
import com.pps.smartenglish.classroom.domain.ClassMember;
import com.pps.smartenglish.classroom.domain.ClassRoom;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.AssignmentView;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.CreateAssignment;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.UpdateAssignment;
import com.pps.smartenglish.classroom.repository.AssignmentRepository;
import com.pps.smartenglish.classroom.repository.AssignmentTargetRepository;
import com.pps.smartenglish.classroom.repository.ClassMemberRepository;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.listening.ForcedRules;
import com.pps.smartenglish.exercise.dto.AttemptStarted;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.service.AttemptService;
import com.pps.smartenglish.exercise.service.ForcedPartsService;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedPartsView;
import com.pps.smartenglish.retention.service.NotificationService;
import com.pps.smartenglish.shared.audit.AuditRecorder;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.persistence.CmsWrites;
import com.pps.smartenglish.shared.persistence.SqlTimes;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-ASG-01, FR-ASG-02: giáo viên, trợ giảng giao một bộ câu hỏi hoặc một câu Viết/Nói chấm AI (D-130) đã xuất bản của khóa cho cả lớp
 * hoặc một số học viên, kèm hạn.
 * Không giao trùng (cùng bài, lớp, hạn) nhờ unique ở DB. Học viên làm qua luồng lượt làm bài thường; bài giao không trừ lượt AI
 * (D-130) và được mở riêng dù unit chưa mở (BankGate hỏi AssignedBanks).
 */
@Service
public class AssignmentService {

    public static final int LIST_LIMIT = 50;
    /** shortcut: trần an toàn cho danh sách của học viên (mới nhất theo hạn), bài chưa nộp cũ hơn trần bị cắt; nâng cấp bằng truy vấn riêng theo trạng thái nếu có học viên vượt. */
    static final int MINE_CAP = 500;
    static final int MINE_SUBMITTED_LIMIT = 50;

    private final AssignmentRepository assignments;
    private final AssignmentTargetRepository targets;
    private final ClassAccess access;
    private final ClassService classes;
    private final ClassMemberRepository members;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final AiAssignmentSubmissions aiSubmissions;
    private final AttemptService attempts;
    private final NotificationService notifications;
    private final CmsWrites writes;
    private final AuditRecorder audit;
    private final ForcedRules forcedRules;
    private final VideoAssignmentPass videoPass;
    private final ForcedPartsService forcedParts;

    AssignmentService(AssignmentRepository assignments, AssignmentTargetRepository targets, ClassAccess access, ClassService classes,
                      ClassMemberRepository members, QuestionBankRepository banks, QuestionRepository questions,
                      AiAssignmentSubmissions aiSubmissions, AttemptService attempts,
                      NotificationService notifications, CmsWrites writes, AuditRecorder audit, ForcedRules forcedRules,
                      VideoAssignmentPass videoPass, ForcedPartsService forcedParts) {
        this.forcedParts = forcedParts;
        this.videoPass = videoPass;
        this.forcedRules = forcedRules;
        this.assignments = assignments;
        this.targets = targets;
        this.access = access;
        this.classes = classes;
        this.members = members;
        this.banks = banks;
        this.questions = questions;
        this.aiSubmissions = aiSubmissions;
        this.attempts = attempts;
        this.notifications = notifications;
        this.writes = writes;
        this.audit = audit;
    }

    @Transactional
    public AssignmentView create(long callerId, long classId, CreateAssignment req) {
        ClassRoom room = access.requireStaff(callerId, classId);
        ClassService.requireOpen(room);
        if (!req.dueAt().isAfter(classes.now())) {
            throw ApiException.validation("dueAt", "Hạn nộp phải ở tương lai");
        }
        if ((req.bankId() == null) == (req.questionId() == null)) {
            throw ApiException.validation("bankId", "Chọn một bộ câu hỏi hoặc một câu Viết/Nói");
        }
        var question = req.questionId() == null ? null : aiQuestion(req.questionId());
        long bankId = question == null ? req.bankId() : question.getBankId();
        String field = question == null ? "bankId" : "questionId";
        // findInfo chỉ trả bộ câu hỏi mà cả chuỗi bài, unit, level, khóa đều đã xuất bản
        var info = banks.findInfo(bankId).orElseThrow(() -> ApiException.validation(field, "Bộ câu hỏi không tồn tại hoặc chưa xuất bản"));
        if (!room.getCourseId().equals(banks.findCourseId(bankId).orElse(null))) {
            throw ApiException.validation(field, "Bộ câu hỏi không thuộc khóa của lớp");
        }
        if (question != null && question.getArchivedAt() != null) {
            throw ApiException.validation("questionId", "Câu hỏi đã bị ẩn (hoàn tác nhập), không giao được");
        }
        if (question == null && questions.countByBankId(bankId) == 0) { // chỉ tính câu chưa lưu trữ
            throw ApiException.validation("bankId", "Bộ câu hỏi chưa có câu nào còn hiệu lực");
        }
        if (question != null && QuestionBank.EXAM.equals(info.mode())) { // D-82: câu của bài thi không luyện, không giao riêng
            throw ApiException.validation(field, "Câu thuộc bài thi, không giao riêng được");
        }
        Set<Long> chosen = req.studentIds() == null ? Set.of() : new HashSet<>(req.studentIds());
        Set<Long> active = new HashSet<>();
        members.findByClassIdAndStatus(classId, ClassMember.ACTIVE).forEach(m -> active.add(m.getUserId()));
        if (!active.containsAll(chosen)) {
            throw ApiException.validation("studentIds", "Có học viên không thuộc lớp");
        }
        if (req.forcedListening() != null && question != null) {
            throw ApiException.validation("forcedListening", "Chỉ ghi đè luật Luyện ép khi giao cả bộ câu hỏi");
        }
        String mode = checkedMode(req.mode(), question != null, info.mode());
        var entity = question == null ? new Assignment(classId, bankId, req.dueAt(), callerId)
                : new Assignment(classId, bankId, question.getId(), question.getType().name(), req.dueAt(), callerId);
        entity.setMode(mode);
        boolean forced = question == null && banks.findById(bankId).map(b -> QuestionBank.LOCKED.equals(b.getPlaybackMode())).orElse(false);
        if (forced) {
            entity.forcedListening(); // D-143: chốt chế độ Luyện ép tại lúc giao
        }
        var a = writes.save(assignments, entity, "assignment_duplicate",
                "Bài này đã được giao cho lớp với cùng hạn nộp");
        targets.saveAll(chosen.stream().map(u -> new AssignmentTarget(a.getId(), u)).toList());
        if (forced || req.forcedListening() != null) {
            // chụp luật lúc giao (kể cả khi không ghi đè) để bài nhất quán dù bộ đổi luật hoặc đổi chế độ sau đó; 409 nếu bộ không LOCKED
            forcedRules.createForAssignment(a.getId(), bankId, req.forcedListening() != null ? req.forcedListening()
                    : new com.pps.smartenglish.exercise.listening.ListeningDtos.RuleInput(null, null, null, null, null));
        }
        var receivers = chosen.isEmpty() ? active : chosen;
        AfterCommit.run(() -> notifications.assignmentNew(receivers, classId, a.getId()));
        var view = views(List.of(a), 0).get(0);
        audit.record("ASSIGNMENT_CREATE", "CLASS", classId, null, view);
        return view;
    }

    /** D-155: mode chỉ PRACTICE|EXAM, chỉ cho bài giao cả bộ, và không hạ bộ thi khóa xuống Luyện tập (sẽ mở gợi ý, kiểm câu). */
    private static String checkedMode(String mode, boolean aiQuestion, String bankMode) {
        if (mode == null) {
            return null;
        }
        if (!QuestionBank.PRACTICE.equals(mode) && !QuestionBank.EXAM.equals(mode)) {
            throw ApiException.validation("mode", "Chế độ chỉ nhận PRACTICE hoặc EXAM");
        }
        if (aiQuestion) {
            throw ApiException.validation("mode", "Chỉ đặt chế độ khi giao cả bộ câu hỏi");
        }
        if (QuestionBank.PRACTICE.equals(mode) && QuestionBank.EXAM.equals(bankMode)) {
            throw ApiException.validation("mode", "Bộ thi không giao ở chế độ Luyện tập được");
        }
        return mode;
    }

    /** D-155: đổi chế độ bài giao. Khóa dòng để hai request cùng bài không chồng nhau; đã có lượt của bài thì 409. */
    @Transactional
    public AssignmentView updateMode(long callerId, long classId, long assignmentId, UpdateAssignment req) {
        access.requireStaff(callerId, classId);
        require(classId, assignmentId);
        Assignment a = assignments.lockById(assignmentId).orElseThrow(AssignmentService::notFound);
        if (!a.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "assignment_cancelled", "Bài này đã được giáo viên hủy");
        }
        String bankMode = banks.findById(a.getBankId()).map(QuestionBank::getMode).orElse(null);
        String mode = checkedMode(req.mode(), a.isAiQuestion(), bankMode);
        if (assignments.hasAttempts(assignmentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "assignment_mode_locked", "Đã có học viên bắt đầu làm, không đổi chế độ được");
        }
        a.setMode(mode);
        assignments.saveAndFlush(a);
        var view = views(List.of(a), 0).get(0);
        audit.record("ASSIGNMENT_MODE", "CLASS", classId, null, view);
        return view;
    }

    /** Câu phải tồn tại và là Viết hoặc Nói: hai dạng chấm AI chạy phiên riêng, không làm trong lượt làm bài. */
    private com.pps.smartenglish.exercise.domain.Question aiQuestion(long questionId) {
        var q = questions.findById(questionId).orElseThrow(() -> ApiException.validation("questionId", "Câu hỏi không tồn tại"));
        if (q.getType() != QuestionType.WRITING && !(q.getType() == QuestionType.SPEAKING && q.getVariant() == null)) {
            throw ApiException.validation("questionId", "Chỉ giao riêng được câu Viết hoặc Nói");
        }
        return q;
    }

    /** Hủy bài giao (idempotent): lượt đã nộp vẫn còn, bài không hiện cho học viên nữa. */
    @Transactional
    public AssignmentView cancel(long callerId, long classId, long assignmentId) {
        access.requireStaff(callerId, classId);
        Assignment a = require(classId, assignmentId);
        if (a.isActive()) {
            a.cancel();
            assignments.saveAndFlush(a);
            audit.record("ASSIGNMENT_CANCEL", "CLASS", classId, null, Map.of("assignmentId", assignmentId));
        }
        return views(List.of(a), 0).get(0);
    }

    /** Nhân sự thấy mọi bài của lớp (kể cả đã hủy); học viên chỉ thấy bài còn hiệu lực dành cho mình, kèm trạng thái của mình. */
    @Transactional(readOnly = true)
    public List<AssignmentView> list(long callerId, long classId) {
        var relation = access.relation(callerId, classId);
        if (relation == ClassAccess.Relation.STUDENT) {
            return views(assignments.forStudentInClass(classId, callerId, PageRequest.of(0, LIST_LIMIT)), callerId);
        }
        return views(assignments.findByClassIdOrderByIdDesc(classId, PageRequest.of(0, LIST_LIMIT)), 0, true);
    }

    /** Mọi bài chưa nộp còn hiệu lực + tối đa MINE_SUBMITTED_LIMIT bài đã nộp gần nhất theo hạn; hạn gần nhất trước. */
    @Transactional(readOnly = true)
    public List<AssignmentView> mine(long userId) {
        var all = views(assignments.forStudent(userId, PageRequest.of(0, MINE_CAP)), userId); // hạn mới nhất trước
        var out = new java.util.ArrayList<AssignmentView>();
        int submitted = 0;
        for (AssignmentView v : all) {
            boolean todo = AssignmentProgressService.NOT_SUBMITTED.equals(v.myStatus()) || AssignmentProgressService.OVERDUE.equals(v.myStatus());
            if (todo || submitted++ < MINE_SUBMITTED_LIMIT) {
                out.add(v);
            }
        }
        java.util.Collections.reverse(out); // hạn gần nhất trước
        return out;
    }

    /** Một bài của chính học viên, kể cả bài đã hủy (D-153, status CANCELLED); không phải người nhận thì 404. */
    @Transactional(readOnly = true)
    public AssignmentView mineOne(long userId, long assignmentId) {
        if (!assignments.isRecipientAnyStatus(assignmentId, userId)) {
            throw notFound();
        }
        return views(List.of(assignments.findById(assignmentId).orElseThrow(AssignmentService::notFound)), userId).get(0);
    }

    /** Bắt đầu hoặc làm tiếp bài được giao; chỉ người nhận. Trả lượt làm bài, nộp qua /api/attempts/{id}/submit như bài thường. */
    @Transactional
    public AttemptStarted start(long userId, long classId, long assignmentId) {
        return start(userId, classId, assignmentId, null);
    }

    /** partIds (D-210): làm lại một số part của bài giao Luyện ép; null = cả bài. */
    @Transactional
    public AttemptStarted start(long userId, long classId, long assignmentId, java.util.List<Long> partIds) {
        require(classId, assignmentId);
        Assignment a = assignments.lockById(assignmentId).orElseThrow(AssignmentService::notFound); // cùng khóa với updateMode: không tạo lượt theo mode cũ
        if (!assignments.isRecipientAnyStatus(assignmentId, userId)) {
            throw notFound();
        }
        if (!a.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "assignment_cancelled", "Bài này đã được giáo viên hủy");
        }
        if (a.isAiQuestion()) {
            throw new ApiException(HttpStatus.CONFLICT, "assignment_not_attemptable", "Bài Viết/Nói làm ở màn Viết/Nói, gửi kèm assignmentId");
        }
        // D-177: bộ có Video, lượt nộp chưa đạt thì làm lại được trong hạn, tối đa app.assignment.video-retry-max lần làm lại
        boolean retry = videoPass.tracked(a) && videoPass.of(a, userId).map(p -> p.notPassed() && videoPass.retriesLeft(p, a, classes.now()) > 0).orElse(false);
        return attempts.startAssigned(a.getBankId(), userId, assignmentId, a.isForcedListening(), a.getMode(), retry, partIds);
    }

    /** D-222: trạng thái nộp theo part của người nhận bài giao Luyện ép. */
    @Transactional(readOnly = true)
    public ForcedPartsView forcedParts(long userId, long classId, long assignmentId) {
        Assignment a = require(classId, assignmentId);
        if (!assignments.isRecipientAnyStatus(assignmentId, userId)) {
            throw notFound();
        }
        return forcedParts.forAssignment(userId, a.getBankId(), assignmentId, a.isForcedListening(), a.getMode());
    }

    Assignment require(long classId, long assignmentId) {
        return assignments.findByIdAndClassId(assignmentId, classId).orElseThrow(AssignmentService::notFound);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "assignment_not_found", "Không tìm thấy bài được giao");
    }

    /** viewerId > 0: điền trạng thái của học viên đó. */
    private List<AssignmentView> views(List<Assignment> rows, long viewerId) {
        return views(rows, viewerId, false);
    }

    /** withCounts: nhân sự xem, điền recipients và submitted bằng một truy vấn gộp. */
    private List<AssignmentView> views(List<Assignment> rows, long viewerId, boolean withCounts) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(Assignment::getId).toList();
        Map<Long, String> titles = new HashMap<>();
        Map<Long, String> bankModes = new HashMap<>();
        assignments.bankTitles(rows.stream().map(Assignment::getBankId).distinct().toList()).forEach(r -> {
            titles.put(((Number) r[0]).longValue(), (String) r[1]);
            bankModes.put(((Number) r[0]).longValue(), (String) r[2]);
        });
        Set<Long> withTargets = new HashSet<>();
        targets.findByAssignmentIdIn(ids).forEach(t -> withTargets.add(t.getAssignmentId()));
        Map<Long, Object[]> counts = new HashMap<>();
        if (withCounts) {
            assignments.recipientCounts(ids).forEach(r -> counts.put(((Number) r[0]).longValue(), r));
        }
        Instant now = classes.now();
        Map<Long, Mine> mine = viewerId > 0 ? myStatuses(rows, viewerId, now) : Map.of();
        // D-177: bộ có Video, "đã nộp" của nhân sự chỉ đếm người đã xong; người chưa đạt đếm riêng
        Map<Long, Integer> notPassed = withCounts ? videoPass.notPassedCounts(videoPass.tracked(rows).stream().map(Assignment::getId).toList()) : Map.of();
        return rows.stream().map(a -> new AssignmentView(a.getId(), a.getClassId(), a.getBankId(), titles.get(a.getBankId()), a.getQuestionId(),
                a.getQuestionType(), a.getDueAt(), a.getStatus(), !withTargets.contains(a.getId()), mine.containsKey(a.getId()) ? mine.get(a.getId()).status() : null,
                a.isAiQuestion() ? null : (a.getMode() != null ? a.getMode() : bankModes.get(a.getBankId())),
                withCounts ? count(counts.get(a.getId()), 1) : null,
                withCounts ? Math.max(0, count(counts.get(a.getId()), 2) - notPassed.getOrDefault(a.getId(), 0)) : null,
                withCounts ? notPassed.getOrDefault(a.getId(), 0) : null, mine.containsKey(a.getId()) ? mine.get(a.getId()).retriesLeft() : null)).toList();
    }

    private static int count(Object[] row, int col) {
        return row == null ? 0 : ((Number) row[col]).intValue();
    }

    private record Mine(String status, Integer retriesLeft) {}

    /**
     * Trạng thái của học viên cho từng bài. Bài của bộ có Video từ nối hoặc Video phản xạ (D-177) lấy lượt đạt (hoặc lượt mới nhất):
     * đã nộp mà chưa đạt là NOT_PASSED (LATE_NOT_PASSED nếu nộp sau hạn), kèm số lần làm lại còn lại; một truy vấn gộp cho các bài đó.
     */
    private Map<Long, Mine> myStatuses(List<Assignment> rows, long userId, Instant now) {
        Map<Long, VideoAssignmentPass.Pick> picks = videoPass.byAssignment(videoPass.tracked(rows), userId);
        Map<Long, Mine> out = new HashMap<>();
        for (Assignment a : rows) {
            var pick = picks.get(a.getId());
            Instant submittedAt;
            if (pick != null) {
                submittedAt = pick.submittedAt();
            } else if (a.isAiQuestion()) {
                submittedAt = aiSubmissions.latestOf(a, userId).map(AssignmentSubmission::submittedAt).orElse(null);
            } else {
                submittedAt = assignments.latestSubmitted(a.getId(), userId).stream().findFirst().map(r -> SqlTimes.instant(r[1])).orElse(null);
            }
            out.put(a.getId(), new Mine(AssignmentProgressService.status(a.getDueAt(), submittedAt, now, pick != null && pick.notPassed()),
                    pick == null ? null : videoPass.retriesLeft(pick, a, now)));
        }
        return out;
    }
}
