package com.pps.smartenglish.exercise.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Nộp bài không sửa entity này mà dùng UPDATE nguyên tử trong repository. Pause, resume và lưu nháp chỉ ghi cột của
 * chúng (DynamicUpdate), nên không ghi đè submitted_at hay điểm nếu nộp đồng thời.
 */
@Entity
@Table(name = "student_exercise_attempts")
@DynamicUpdate
public class StudentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private Long bankId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    /** Tổng credit các câu (2 chữ số thập phân), D-44. */
    private BigDecimal score;

    @Column(name = "max_score")
    private Integer maxScore;

    /** D-166: điểm máy chấm trước khi giáo viên sửa điểm lượt; null khi chưa có sửa. */
    @Column(name = "machine_score")
    private BigDecimal machineScore;

    /** Null: không giới hạn thời gian (copy từ bank lúc bắt đầu). */
    @Column(name = "time_limit_sec", updatable = false)
    private Integer timeLimitSec;

    /** Thời gian đã chạy trước các lần tạm dừng; đoạn đang chạy được cộng thêm khi tính còn lại. */
    @Column(name = "time_used_sec", nullable = false)
    private int timeUsedSec;

    /** Lúc bắt đầu đoạn đang chạy; null khi đang tạm dừng. */
    @Column(name = "resumed_at")
    private Instant resumedAt;

    /** FR-ASG-02: lượt làm của bài được giao; null với bài thường. Lượt này không trừ lượt AI (D-130). */
    @Column(name = "assignment_id", updatable = false)
    private Long assignmentId;

    /** FR-EX-10: FULL hoặc COUNT_ONLY (Luyện ép), sao chép từ bộ lúc bắt đầu. rule_id: luật Luyện ép đang áp, null = mặc định cấu hình. */
    @Column(updatable = false)
    private String mode;

    @Column(name = "result_mode", nullable = false, updatable = false)
    private String resultMode = FULL;

    @Column(name = "rule_id", updatable = false)
    private Long ruleId;

    /** D-152: lượt Luyện thêm, danh sách câu nằm ở attempt_questions thay vì cả bộ; bank_id là bộ neo. */
    @Column(nullable = false, updatable = false)
    private boolean extra;

    /** D-210: lượt Luyện ép làm lại một số part; danh sách câu nằm ở attempt_questions như lượt Luyện thêm. */
    @Column(name = "part_retry", nullable = false, updatable = false)
    private boolean partRetry;

    /** D-222: false với lượt theo part cho tới khi mọi câu hiệu lực của bộ đã được nộp; xem StudentAttemptRepository.markBankCompleted. */
    @Column(name = "completes_bank", nullable = false)
    private boolean completesBank = true;

    /** D-187: khóa học viên chọn khi làm đề luyện tập; null với bộ thường (khóa suy từ topic). */
    @Column(name = "course_id", updatable = false)
    private Long courseId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft_answers")
    private JsonNode draftAnswers;

    public static final String FULL = "FULL";
    public static final String COUNT_ONLY = "COUNT_ONLY";

    protected StudentAttempt() {}

    public StudentAttempt(Long userId, Long bankId, Instant startedAt, Integer timeLimitSec) {
        this.userId = userId;
        this.bankId = bankId;
        this.startedAt = startedAt;
        this.timeLimitSec = timeLimitSec;
        this.resumedAt = startedAt;
    }

    public StudentAttempt(Long userId, Long bankId, Instant startedAt, Integer timeLimitSec, Long assignmentId) {
        this(userId, bankId, startedAt, timeLimitSec);
        this.assignmentId = assignmentId;
    }

    /** Lượt Luyện ép: sau khi nộp chỉ biết số câu đúng. */
    public StudentAttempt countOnly(Long ruleId) {
        this.resultMode = COUNT_ONLY;
        this.ruleId = ruleId;
        return this;
    }

    /** D-151: chế độ lượt đã chọn; null = theo bộ (lượt cũ, bộ ngoài phạm vi IELTS). */
    public String getMode() { return mode; }
    public StudentAttempt withMode(String mode) {
        this.mode = mode;
        return this;
    }

    public StudentAttempt asExtra() {
        this.extra = true;
        return this;
    }

    public StudentAttempt asPartRetry() {
        this.partRetry = true;
        this.completesBank = false;
        return this;
    }

    public StudentAttempt withCourse(Long courseId) {
        this.courseId = courseId;
        return this;
    }

    public Long getCourseId() { return courseId; }
    public boolean isExtra() { return extra; }
    public boolean isPartRetry() { return partRetry; }
    public boolean isCompletesBank() { return completesBank; }
    /** Lượt có danh sách câu riêng thay vì cả bộ. */
    public boolean hasOwnQuestions() { return extra || partRetry; }
    /** Lượt làm lại một phần không xét thưởng điểm cao của cả bộ: maxScore 0 thì RetentionListener bỏ qua. */
    public int rewardMax(int max) { return partRetry ? 0 : max; }
    public boolean isCountOnly() { return COUNT_ONLY.equals(resultMode); }
    public Long getRuleId() { return ruleId; }
    public Long getAssignmentId() { return assignmentId; }
    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Long getBankId() { return bankId; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public BigDecimal getScore() { return score; }
    public BigDecimal getMachineScore() { return machineScore; }
    public Integer getMaxScore() { return maxScore; }
    public Integer getTimeLimitSec() { return timeLimitSec; }
    public JsonNode getDraftAnswers() { return draftAnswers; }

    /** Null nếu không giới hạn thời gian. Không âm. */
    public Long remainingSec(Instant now) {
        if (timeLimitSec == null) {
            return null;
        }
        long running = resumedAt == null ? 0 : Math.max(0, Duration.between(resumedAt, now).getSeconds());
        return Math.max(0, timeLimitSec - timeUsedSec - running);
    }

    public boolean paused() {
        return timeLimitSec != null && resumedAt == null;
    }

    /** Hết giờ khi đang chạy đồng hồ. Lượt đang tạm dừng không hết giờ. */
    public boolean expired(Instant now) {
        if (timeLimitSec == null || resumedAt == null) {
            return false;
        }
        return remainingSec(now) == 0;
    }

    /** Dừng đồng hồ: cộng đoạn vừa chạy vào thời gian đã dùng. */
    public void pause(Instant now) {
        timeUsedSec += (int) Math.max(0, Duration.between(resumedAt, now).getSeconds());
        resumedAt = null;
    }

    public void resume(Instant now) {
        resumedAt = now;
    }

    public void saveDraft(JsonNode answers) {
        draftAnswers = answers;
    }

    public int getTimeUsedSec() { return timeUsedSec; }
    public Instant getResumedAt() { return resumedAt; }
}
