package com.pps.smartenglish.exercise.domain;

import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "question_banks")
public class QuestionBank extends Auditable {

    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    /** D-11: luyện tập được tạm dừng; kiểm tra/thi thì không. */
    public static final String PRACTICE = "PRACTICE";
    public static final String EXAM = "EXAM";
    /** Bộ của khóa học (có topic) hoặc đề kiểm tra đầu vào (FR-TEST-01, không topic, luôn EXAM, bắt buộc time_limit_sec). */
    public static final String COURSE = "COURSE";
    public static final String PLACEMENT = "PLACEMENT";
    public static final String IELTS = "IELTS";
    public static final String CEFR = "CEFR";
    /** D-152: bộ neo của các lượt Luyện thêm (không topic, không hiển thị). */
    public static final String EXTRA = "EXTRA";
    /** D-187: đề luyện tập gắn khóa/topic qua bảng practice_set_*, không topic cha. */
    public static final String PRACTICE_SET = "PRACTICE_SET";
    /** D-135: FREE nghe và tua tự do; EXAM tự phát, không thao tác; LOCKED = Nghe ép (FR-EX-10). */
    public static final String FREE = "FREE";
    public static final String LOCKED = "LOCKED";
    public static final int DEFAULT_PASS_PCT = 70;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Không đổi được sau khi tạo: bộ câu hỏi không chuyển topic. */
    @Column(name = "topic_id", updatable = false)
    private Long topicId;

    @Column(name = "lesson_id")
    private Long lessonId;

    private String title;

    @Column(name = "is_trial")
    private boolean trial;

    /** DRAFT/PUBLISHED; đường đọc của học viên chỉ thấy PUBLISHED (QuestionBankRepository.findInfo). */
    private String status = DRAFT;

    /** Null: không giới hạn thời gian. */
    @Column(name = "time_limit_sec")
    private Integer timeLimitSec;

    /** Chỉ đề đầu vào IELTS (D-262); trống = mặc định cấu hình. */
    @Column(name = "writing_time_limit_sec")
    private Integer writingTimeLimitSec;

    /** Đề đầu vào IELTS (D-263): giây theo kỹ năng tự chấm; trống = mặc định cấu hình. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skill_time_limits")
    private Map<String, Integer> skillTimeLimits;

    private String mode = PRACTICE;

    @Column(updatable = false)
    private String purpose = COURSE;

    @Column(name = "placement_kind", length = 10, updatable = false)
    private String placementKind;

    @Column(name = "playback_mode")
    private String playbackMode = FREE;

    /** Số lần nghe chế độ EXAM; null = mặc định cấu hình. Chế độ LOCKED lấy số lần nghe từ luật Nghe ép. */
    @Column(name = "play_limit")
    private Integer playLimit;

    /** D-145: ngưỡng Đạt (%) của bài thường, 1..100; mặc định 70. */
    @Column(name = "pass_pct")
    private int passPct = DEFAULT_PASS_PCT;

    /** Chỉ dùng cho PRACTICE_SET. */
    private String description;
    private String skill;
    private String level;

    @Column(name = "thumbnail_asset_id")
    private Long thumbnailAssetId;

    /** FR-LMS-06: phần học và thứ tự chung với bài giảng trong topic; chỉ đổi bằng SQL khi lưu bố cục. */
    @Column(name = "section_id", insertable = false, updatable = false)
    private Long sectionId;

    @Column(name = "sort_order", updatable = false)
    private int sortOrder;

    protected QuestionBank() {}

    /** Đề kiểm tra đầu vào: không topic, chế độ EXAM, có giới hạn thời gian. */
    public static QuestionBank placement(String title, int timeLimitSec, String kind) {
        var bank = new QuestionBank(null, null, title, false);
        bank.purpose = PLACEMENT;
        bank.mode = EXAM;
        bank.timeLimitSec = timeLimitSec;
        bank.placementKind = kind == null ? IELTS : kind;
        return bank;
    }

    public static QuestionBank practiceSet(String title) {
        var bank = new QuestionBank(null, null, title, false);
        bank.purpose = PRACTICE_SET;
        return bank;
    }

    public QuestionBank(Long topicId, Long lessonId, String title, boolean trial) {
        this.topicId = topicId;
        this.lessonId = lessonId;
        this.title = title;
        this.trial = trial;
    }

    public Long getId() { return id; }
    public Long getTopicId() { return topicId; }
    public Long getLessonId() { return lessonId; }
    public String getTitle() { return title; }
    public boolean isTrial() { return trial; }
    public String getStatus() { return status; }
    public Integer getTimeLimitSec() { return timeLimitSec; }
    public Integer getWritingTimeLimitSec() { return writingTimeLimitSec; }
    public Map<String, Integer> getSkillTimeLimits() { return skillTimeLimits; }
    public void setSkillTimeLimits(Map<String, Integer> skillTimeLimits) { this.skillTimeLimits = skillTimeLimits; }
    public void setWritingTimeLimitSec(Integer writingTimeLimitSec) { this.writingTimeLimitSec = writingTimeLimitSec; }
    public String getMode() { return mode; }
    public String getPurpose() { return purpose; }
    public String getPlacementKind() { return isPlacement() ? (placementKind == null ? IELTS : placementKind) : null; }
    public String getPlaybackMode() { return playbackMode; }
    public Integer getPlayLimit() { return playLimit; }
    public int getPassPct() { return passPct; }
    public boolean isPlacement() { return PLACEMENT.equals(purpose); }
    public boolean isExtra() { return EXTRA.equals(purpose); }
    public boolean isPracticeSet() { return PRACTICE_SET.equals(purpose); }
    public String getDescription() { return description; }
    public String getSkill() { return skill; }
    public String getLevel() { return level; }
    public Long getThumbnailAssetId() { return thumbnailAssetId; }
    public Long getSectionId() { return sectionId; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public void setDescription(String description) { this.description = description; }
    public void setSkill(String skill) { this.skill = skill; }
    public void setLevel(String level) { this.level = level; }
    public void setThumbnailAssetId(Long thumbnailAssetId) { this.thumbnailAssetId = thumbnailAssetId; }

    public void setLessonId(Long lessonId) { this.lessonId = lessonId; }
    public void setTitle(String title) { this.title = title; }
    public void setTrial(boolean trial) { this.trial = trial; }
    public void setStatus(String status) { this.status = status; }
    public void setTimeLimitSec(Integer timeLimitSec) { this.timeLimitSec = timeLimitSec; }
    public void setMode(String mode) { this.mode = mode; }
    public void setPlaybackMode(String playbackMode) { this.playbackMode = playbackMode; }
    public void setPlayLimit(Integer playLimit) { this.playLimit = playLimit; }
    public void setPassPct(int passPct) { this.passPct = passPct; }
}
