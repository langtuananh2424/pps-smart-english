package com.pps.smartenglish.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pps.smartenglish.ai.domain.AiJobKind;
import com.pps.smartenglish.ai.domain.WritingSession;
import com.pps.smartenglish.ai.dto.WritingDtos.AnswerAccepted;
import com.pps.smartenglish.ai.dto.WritingDtos.DraftAccepted;
import com.pps.smartenglish.ai.dto.WritingDtos.RootQuestion;
import com.pps.smartenglish.ai.dto.WritingDtos.SessionCreated;
import com.pps.smartenglish.ai.dto.WritingDtos.SubmitAccepted;
import com.pps.smartenglish.ai.repository.AiJobRepository;
import com.pps.smartenglish.ai.repository.WritingSessionRepository;
import com.pps.smartenglish.ai.service.WritingQuestionSource.WritingQuestion;
import com.pps.smartenglish.commerce.service.EmailVerification;
import com.pps.smartenglish.shared.error.ApiException;
import com.pps.smartenglish.shared.idempotency.IdempotencyService;
import com.pps.smartenglish.shared.idempotency.IdempotencyService.Outcome;
import java.time.Clock;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-AI-01: viết phát triển ý (Scaffolding) rồi nộp chấm. Chỉ bước nộp trừ lượt (Q-15). */
@Service
public class WritingService {

    /** Số câu hỏi đào sâu tối đa; đủ thì code tự đặt READY. Chưa đủ MIN thì bỏ qua `done` của model. */
    static final int MAX_FOLLOWUPS = 3;
    static final int MIN_FOLLOWUPS = 2;
    static final String ASSISTANT = "ASSISTANT";
    static final String STUDENT = "STUDENT";

    private final WritingSessionRepository sessions;
    private final AiJobRepository jobs;
    private final AiJobService aiJobs;
    private final AiQuotaService quota;
    private final AiGuard guard;
    private final WritingQuestionSource questions;
    private final AssignedAiWork assigned;
    private final AttemptLinks attemptLinks;
    private final ReflexProgress reflex;
    private final EmailVerification emailVerification;
    private final IdempotencyService idempotency;
    private final ObjectMapper mapper;
    private final Clock clock;

    WritingService(WritingSessionRepository sessions, AiJobRepository jobs, AiJobService aiJobs, AiQuotaService quota,
                   AiGuard guard, WritingQuestionSource questions, AssignedAiWork assigned, AttemptLinks attemptLinks, ReflexProgress reflex, EmailVerification emailVerification,
                   IdempotencyService idempotency, ObjectMapper mapper, Clock clock) {
        this.reflex = reflex;
        this.sessions = sessions;
        this.jobs = jobs;
        this.aiJobs = aiJobs;
        this.quota = quota;
        this.guard = guard;
        this.questions = questions;
        this.assigned = assigned;
        this.attemptLinks = attemptLinks;
        this.emailVerification = emailVerification;
        this.idempotency = idempotency;
        this.mapper = mapper;
        this.clock = clock;
    }

    /**
     * Không gọi AI. Có assignmentId (bài giáo viên giao, D-130): không kiểm lượt, dùng lại phiên đang làm dở của bài đó,
     * và chặn khi đã nộp rồi; vẫn qua giới hạn tần suất.
     */
    @Transactional
    public SessionCreated create(long userId, long questionId, Long assignmentId, Long attemptId) {
        emailVerification.require(userId);
        if (attemptId != null) {
            attemptLinks.requireOpen(userId, attemptId, questionId); // D-145: điểm AI về sau cộng vào lượt này
        }
        if (assignmentId != null) {
            assigned.requireRecipient(userId, assignmentId, questionId); // trước find: người không được giao nhận 404, không lộ lý do khóa
        }
        WritingQuestion q = questions.findForNewSession(questionId, userId, assignmentId != null, attemptId != null);
        if (attemptId == null && assignmentId == null) {
            attemptLinks.requireNotInOpenAttempt(userId, questionId); // D-147: không luyện riêng câu đang nằm trong lượt mở
        }
        if (assignmentId == null) {
            guard.rateLimit(userId);
            if (!attemptLinks.isAssigned(attemptId)) { // D-130: lượt của bài giao không trừ lượt AI
                quota.requireAvailable(userId, q.courseId(), q.aiTask());
            }
        } else {
            assigned.lock(assignmentId); // cùng người bấm hai lần song song: bên sau chờ rồi dùng lại phiên của bên trước
            var open = sessions.findFirstByAssignmentIdAndUserIdAndStatusInOrderByIdDesc(assignmentId, userId,
                    java.util.List.of(WritingSession.ACTIVE, WritingSession.READY));
            if (open.isPresent()) {
                return new SessionCreated(open.get().getId(), new RootQuestion(q.id(), q.prompt(), q.payload()));
            }
            requireNotSubmitted(assignmentId, userId);
            guard.rateLimit(userId);
        }
        ArrayNode turns = mapper.createArrayNode().add(turn(ASSISTANT, q.prompt()));
        var s = sessions.save(new WritingSession(userId, q.id(), turns, assignmentId, attemptId));
        return new SessionCreated(s.getId(), new RootQuestion(q.id(), q.prompt(), q.payload()));
    }

    @Transactional
    public AnswerAccepted answer(long userId, long sessionId, String text) {
        var s = load(userId, sessionId);
        if (!WritingSession.ACTIVE.equals(s.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "session_not_active", "Phiên viết không còn nhận câu trả lời");
        }
        guard.rateLimit(userId);
        WritingQuestion q = questions.find(s.getQuestionId(), userId, s.getAssignmentId() != null, s.getAttemptId() != null);
        requireAllowance(s, q, userId);
        requireIdle(s);
        s.setTurns(append(s.getTurns(), STUDENT, text));
        if (s.getStep() >= MAX_FOLLOWUPS) {
            s.setStatus(WritingSession.READY); // đủ câu hỏi đào sâu: không cần gọi AI nữa
            sessions.save(s);
            return new AnswerAccepted(null, WritingSession.READY);
        }
        guard.requireCapacity();
        sessions.save(s);
        ObjectNode in = baseInput(s, q).put("asked", s.getStep());
        in.set("turns", s.getTurns());
        return new AnswerAccepted(aiJobs.enqueue(userId, AiJobKind.SCAFFOLD_FOLLOWUP, in, s.getId()).getId(), WritingSession.ACTIVE);
    }

    @Transactional
    public DraftAccepted draft(long userId, long sessionId) {
        var s = load(userId, sessionId);
        if (!WritingSession.READY.equals(s.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "session_not_ready", "Chưa đủ câu trả lời để tạo bản nháp");
        }
        guard.rateLimit(userId);
        WritingQuestion q = questions.find(s.getQuestionId(), userId, s.getAssignmentId() != null, s.getAttemptId() != null);
        requireAllowance(s, q, userId);
        requireIdle(s);
        guard.requireCapacity();
        ObjectNode in = baseInput(s, q);
        in.set("turns", s.getTurns());
        return new DraftAccepted(aiJobs.enqueue(userId, AiJobKind.SCAFFOLD_DRAFT, in, s.getId()).getId());
    }

    /** Một transaction: trừ lượt + tạo job WRITING_GRADE + session SUBMITTED. Idempotency-Key chống trừ lượt hai lần. */
    public Outcome<SubmitAccepted> submit(long userId, long sessionId, String finalText, String idempotencyKey) {
        String hash = IdempotencyService.sha256(sessionId + ":" + finalText);
        return idempotency.execute(userId, idempotencyKey, hash, HttpStatus.ACCEPTED.value(), SubmitAccepted.class,
                () -> doSubmit(userId, sessionId, finalText));
    }

    private SubmitAccepted doSubmit(long userId, long sessionId, String finalText) {
        var s = load(userId, sessionId);
        if (WritingSession.SUBMITTED.equals(s.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "session_submitted", "Phiên viết này đã được nộp");
        }
        WritingQuestion q = questions.find(s.getQuestionId(), userId, s.getAssignmentId() != null, s.getAttemptId() != null);
        ObjectNode in = baseInput(s, q);
        in.put("text", finalText);
        in.put("wordCount", WordStats.count(finalText));
        in.put("copiedWords", WordStats.copiedFromPrompt(finalText, q.task()));
        attemptLinks.requireOpenLocked(s.getAttemptId()); // trước khi trừ lượt: lượt tự nộp đồng thời thì 409, không mất lượt
        if (s.getAttemptId() != null) {
            reflex.requireWriteSlot(s.getAttemptId(), q.id(), q.maxSubmits()); // D-158: bước Viết của VIDEO_SHORT tối đa N lần nộp
        }
        if (q.maxSubmits() > 0) { // D-177: bước Viết của VIDEO_SHORT chấm GV; lần nộp cuối được sinh bản sửa nếu chưa đạt
            in.put("reflexGv", true);
            in.put("wantCorrection", s.getAttemptId() != null && reflex.writeUsed(s.getAttemptId(), q.id()) + 1 >= q.maxSubmits());
        }
        Long jobId;
        if (s.getAssignmentId() == null && attemptLinks.isAssigned(s.getAttemptId())) {
            // D-130: phiên trong lượt của bài giao không trừ lượt AI, vẫn qua giới hạn tần suất và hàng đợi
            jobId = aiJobs.enqueueUncharged(userId, AiJobKind.WRITING_GRADE, in, s.getId(), s.getAttemptId());
        } else if (s.getAssignmentId() == null) {
            jobId = aiJobs.enqueueCharged(userId, AiJobKind.WRITING_GRADE, in, s.getId(), s.getAttemptId(), q.aiTask(), q.courseId())
                    .orElseThrow(quota::exhausted);
        } else { // D-130: bài giao không trừ lượt, vẫn qua giới hạn tần suất và hàng đợi
            assigned.requireRecipient(userId, s.getAssignmentId(), q.id());
            assigned.lock(s.getAssignmentId()); // hai phiên cùng bài (phiên cũ chấm lỗi) không cùng qua được kiểm tra đã nộp
            requireNotSubmitted(s.getAssignmentId(), userId);
            jobId = aiJobs.enqueueUncharged(userId, AiJobKind.WRITING_GRADE, in, s.getId(), s.getAttemptId());
        }
        // chặn nộp đồng thời bằng hai khóa khác nhau: bên thua rollback, kéo theo cả lượt đã trừ
        if (sessions.claimSubmit(s.getId(), jobId, Instant.now(clock)) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "session_submitted", "Phiên viết này đã được nộp");
        }
        return new SubmitAccepted(jobId, "PENDING", quota.available(userId, q.courseId()));
    }

    /** D-147: phiên gắn lượt đã nộp thì khóa mọi bước ghi, kể cả khi lượt tự nộp lúc hết giờ. */
    private WritingSession load(long userId, long sessionId) {
        var s = sessions.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "session_not_found", "Không tìm thấy phiên viết"));
        attemptLinks.requireAttemptOpen(s.getAttemptId());
        return s;
    }

    /** Phiên của bài giao: không kiểm lượt mà kiểm bài còn giao cho học viên; phiên thường: còn đủ lượt (Q-15). */
    private void requireAllowance(WritingSession s, WritingQuestion q, long userId) {
        if (s.getAssignmentId() == null) {
            if (!attemptLinks.isAssigned(s.getAttemptId())) {
                quota.requireAvailable(userId, q.courseId(), q.aiTask());
            }
        } else {
            assigned.requireRecipient(userId, s.getAssignmentId(), q.id());
        }
    }

    private void requireNotSubmitted(long assignmentId, long userId) {
        if (sessions.hasSubmittedAssignment(assignmentId, userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "assignment_submitted", "Bạn đã nộp bài được giao này");
        }
    }

    private void requireIdle(WritingSession s) {
        if (jobs.existsScaffoldInFlight(s.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "session_busy", "Cam đang xử lý bước trước, vui lòng chờ");
        }
    }

    private ObjectNode baseInput(WritingSession s, WritingQuestion q) {
        ObjectNode in = mapper.createObjectNode();
        in.put("sessionId", s.getId());
        in.put("courseTitle", q.courseTitle());
        in.put("task", q.task());
        if (q.requiredWords() != null) {
            in.put("requiredWords", q.requiredWords());
        }
        return in;
    }

    private ArrayNode append(JsonNode turns, String role, String text) {
        ArrayNode copy = ((ArrayNode) turns).deepCopy();
        copy.add(turn(role, text));
        return copy;
    }

    private ObjectNode turn(String role, String text) {
        return mapper.createObjectNode().put("role", role).put("text", text);
    }
}
