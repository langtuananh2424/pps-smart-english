package com.pps.smartenglish.placement.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Lượt kiểm tra đầu vào. Khách không có user: xác thực bằng hash token. Mọi thay đổi chạy
 * dưới khóa dòng (PlacementAttemptRepository.lockById) nên nộp hai lần song song chỉ một bên thắng.
 */
@Entity
@Table(name = "placement_attempts")
@DynamicUpdate
public class PlacementAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private Long bankId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "guest_token_hash")
    private String guestTokenHash;

    @Column(name = "full_name", length = 100)
    private String fullName;

    @Column(length = 15)
    private String phone;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "time_limit_sec", nullable = false, updatable = false)
    private int timeLimitSec;

    @Column(name = "deadline_at", nullable = false, updatable = false)
    private Instant deadlineAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft_answers")
    private JsonNode draftAnswers;

    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode answers;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    /** {SKILL: {correct, total, percent, band, level}}; không có đáp án đúng của từng câu. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skill_results")
    private JsonNode skillResults;

    @Column(name = "overall_band")
    private BigDecimal overallBand;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_level", length = 8)
    private CefrLevel overallLevel;

    /** Null = đường mặc định, chỉ có phần tự chấm. */
    @Column(name = "link_id", updatable = false)
    private Long linkId;

    @Column(name = "exam_code", length = 8, updatable = false)
    private String examCode;

    @Column(name = "session_id")
    private Long sessionId;

    /** Chụp lúc bắt đầu lượt; khác null = lượt có phần Viết. */
    @Column(name = "writing_time_limit_sec", updatable = false)
    private Integer writingTimeLimitSec;

    @Column(name = "writing_started_at")
    private Instant writingStartedAt;

    @Column(name = "writing_deadline_at")
    private Instant writingDeadlineAt;

    @Column(name = "writing_submitted_at")
    private Instant writingSubmittedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "writing_draft")
    private JsonNode writingDraft;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "writing_answers")
    private JsonNode writingAnswers;

    /** Chụp lúc bắt đầu lượt. */
    @Column(name = "has_speaking", nullable = false)
    private boolean hasSpeaking;

    @Column(name = "speaking_invited_at")
    private Instant speakingInvitedAt;

    @Column(name = "speaking_room_url", length = 500)
    private String speakingRoomUrl;

    @Column(name = "speaking_absent_at")
    private Instant speakingAbsentAt;

    /** Đã xin thi ngay; giữ sau khi mời hoặc vắng để gỡ dấu vắng thì trở lại hàng chờ. */
    @Column(name = "speaking_requested_at")
    private Instant speakingRequestedAt;

    @Column(name = "speaking_declined_at")
    private Instant speakingDeclinedAt;

    /** Thi lại Nói sau khi vắng. */
    @Column(name = "speaking_retake", nullable = false)
    private boolean speakingRetake;

    protected PlacementAttempt() {}

    public PlacementAttempt(Long bankId, Long userId, String guestTokenHash, Instant startedAt, int timeLimitSec) {
        this.bankId = bankId;
        this.userId = userId;
        this.guestTokenHash = guestTokenHash;
        this.startedAt = startedAt;
        this.timeLimitSec = timeLimitSec;
        this.deadlineAt = startedAt.plusSeconds(timeLimitSec);
    }

    public Long getId() { return id; }
    public Long getBankId() { return bankId; }
    public Long getUserId() { return userId; }
    public String getGuestTokenHash() { return guestTokenHash; }
    public Instant getStartedAt() { return startedAt; }
    public int getTimeLimitSec() { return timeLimitSec; }
    public Instant getDeadlineAt() { return deadlineAt; }
    public JsonNode getDraftAnswers() { return draftAnswers; }
    public Instant getSubmittedAt() { return submittedAt; }
    public JsonNode getSkillResults() { return skillResults; }
    public BigDecimal getOverallBand() { return overallBand; }
    public CefrLevel getOverallLevel() { return overallLevel; }

    public String getPhone() { return phone; }
    public Long getLinkId() { return linkId; }
    public String getExamCode() { return examCode; }
    public Long getSessionId() { return sessionId; }
    public Integer getWritingTimeLimitSec() { return writingTimeLimitSec; }
    public Instant getWritingStartedAt() { return writingStartedAt; }
    public Instant getWritingDeadlineAt() { return writingDeadlineAt; }
    public Instant getWritingSubmittedAt() { return writingSubmittedAt; }
    public JsonNode getWritingDraft() { return writingDraft; }
    public JsonNode getWritingAnswers() { return writingAnswers; }

    public boolean hasSpeaking() { return hasSpeaking; }
    public Instant getSpeakingInvitedAt() { return speakingInvitedAt; }
    public String getSpeakingRoomUrl() { return speakingRoomUrl; }
    public Instant getSpeakingAbsentAt() { return speakingAbsentAt; }
    public boolean isSpeakingRetake() { return speakingRetake; }
    public Instant getSpeakingRequestedAt() { return speakingRequestedAt; }
    public Instant getSpeakingDeclinedAt() { return speakingDeclinedAt; }

    /** Đang chờ duyệt; người gọi còn phải loại lượt đã có band Nói. */
    public boolean speakingPending() {
        return speakingRequestedAt != null && speakingInvitedAt == null && speakingAbsentAt == null;
    }

    public void withSpeaking() {
        this.hasSpeaking = true;
    }

    /** Gọi lại để đổi link; url null = mời không kèm link. */
    public void inviteSpeaking(Instant now, String url) {
        this.speakingInvitedAt = now;
        this.speakingRoomUrl = url;
    }

    /** null = gỡ dấu vắng. Lời mời cũ bỏ theo: thi tiếp thì giáo viên mời lại. */
    public void markSpeakingAbsent(Instant now) {
        this.speakingAbsentAt = now;
        this.speakingInvitedAt = null;
        this.speakingRoomUrl = null;
    }

    public void requestSpeaking(Instant now) {
        clearAbsence();
        this.speakingRequestedAt = now;
        this.speakingDeclinedAt = null;
    }

    public void withdrawSpeakingRequest() {
        this.speakingRequestedAt = null;
    }

    public void declineSpeaking(Instant now) {
        this.speakingRequestedAt = null;
        this.speakingDeclinedAt = now;
    }

    /** Chọn ca thi Nói: bỏ yêu cầu thi ngay, dấu hẹn lại và dấu vắng. */
    public void chooseSession(Long sessionId) {
        clearAbsence();
        this.sessionId = sessionId;
        this.speakingRequestedAt = null;
        this.speakingDeclinedAt = null;
    }

    /** Nhả chỗ ở ca. */
    public void releaseSession() {
        this.sessionId = null;
    }

    /** Vắng rồi thi tiếp là thi lại; lời mời cũ đã bỏ lúc đánh vắng. */
    private void clearAbsence() {
        if (speakingAbsentAt != null) {
            this.speakingRetake = true;
            this.speakingAbsentAt = null;
        }
    }

    public boolean hasWriting() {
        return writingTimeLimitSec != null;
    }

    public void viaLink(Long linkId) {
        this.linkId = linkId;
    }

    public void withWriting(int timeLimitSec, String examCode) {
        this.writingTimeLimitSec = timeLimitSec;
        this.examCode = examCode;
    }

    public void renewGuestToken(String hash) {
        this.guestTokenHash = hash;
    }

    public void startWriting(Instant now) {
        this.writingStartedAt = now;
        this.writingDeadlineAt = now.plusSeconds(writingTimeLimitSec);
    }

    public void saveWritingDraft(JsonNode answers) {
        this.writingDraft = answers;
    }

    public void submitWriting(Instant now, JsonNode answers) {
        this.writingSubmittedAt = now;
        this.writingAnswers = answers;
    }

    /** Band tổng sau khi có điểm chấm tay. */
    public void overall(BigDecimal band) {
        this.overallBand = band;
    }

    public boolean submitted() {
        return submittedAt != null;
    }

    public void saveDraft(JsonNode answers) {
        this.draftAnswers = answers;
    }

    public void submit(Instant now, JsonNode answers, JsonNode skillResults, BigDecimal overallBand, CefrLevel overallLevel) {
        this.submittedAt = now;
        this.answers = answers;
        this.skillResults = skillResults;
        this.overallBand = overallBand;
        this.overallLevel = overallLevel;
    }

    public void contact(String fullName, String phone) {
        this.fullName = fullName;
        this.phone = phone;
    }
}
