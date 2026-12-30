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

    /** Làm theo từng phần (D-263); submitted_at là lúc xong mọi phần. */
    @Column(nullable = false, updatable = false)
    private boolean stepped;

    /** Số lần nghe mỗi đoạn, chụp lúc bắt đầu lượt; null = nghe tự do, 0 = không giới hạn lần. */
    @Column(name = "listen_limit", updatable = false)
    private Integer listenLimit;

    /** Thiếu kỹ năng mà đề có câu lúc bắt đầu (D-269): không có band tổng. */
    @Column(nullable = false, updatable = false)
    private boolean partial;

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

    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public Long getLinkId() { return linkId; }
    public String getExamCode() { return examCode; }
    public boolean isStepped() { return stepped; }
    public Integer getListenLimit() { return listenLimit; }
    public boolean isPartial() { return partial; }

    /** Gọi trước khi lưu lần đầu: lượt qua ca thi luôn làm theo từng phần. */
    public void viaLink(Long linkId, String examCode, int listenLimit, boolean partial) {
        this.partial = partial;
        this.linkId = linkId;
        this.listenLimit = listenLimit;
        this.examCode = examCode;
        this.stepped = true;
    }

    public void renewGuestToken(String hash) {
        this.guestTokenHash = hash;
    }

    /** Gộp kết quả của phần tự chấm vừa nộp. */
    public void skillResults(JsonNode merged) {
        this.skillResults = merged;
    }

    /** Xong mọi phần; band tổng tính riêng vì còn chờ chấm. */
    public void complete(Instant now) {
        this.submittedAt = now;
    }

    public void overall(BigDecimal band, CefrLevel level) {
        this.overallBand = band;
        this.overallLevel = level;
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
