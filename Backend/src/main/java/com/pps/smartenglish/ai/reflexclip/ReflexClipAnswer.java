package com.pps.smartenglish.ai.reflexclip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** D-248: câu trả lời viết của bước 1, một dòng mỗi câu mỗi vòng. Kết quả chấm null khi job của vòng còn chạy. */
@Entity
@Table(name = "reflex_clip_answers")
public class ReflexClipAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false, updatable = false)
    private Long attemptId;

    @Column(name = "question_id", nullable = false, updatable = false)
    private Long questionId;

    @Column(name = "round", nullable = false, updatable = false)
    private int round;

    @Column(name = "answer_text", nullable = false, updatable = false)
    private String answerText;

    @Column(name = "job_id", nullable = false, updatable = false)
    private Long jobId;

    @Column(name = "level")
    private String level;

    @Column(name = "serious_error")
    private Boolean seriousError;

    @Column(name = "passed")
    private Boolean passed;

    @Column(name = "note")
    private String note;

    @Column(name = "correction")
    private String correction;

    protected ReflexClipAnswer() {}

    public ReflexClipAnswer(long attemptId, long questionId, int round, String answerText, long jobId) {
        this.attemptId = attemptId;
        this.questionId = questionId;
        this.round = round;
        this.answerText = answerText;
        this.jobId = jobId;
    }

    void grade(String level, boolean seriousError, boolean passed, String note, String correction) {
        this.level = level;
        this.seriousError = seriousError;
        this.passed = passed;
        this.note = note;
        this.correction = correction;
    }

    public Long getId() { return id; }
    public Long getAttemptId() { return attemptId; }
    public Long getQuestionId() { return questionId; }
    public int getRound() { return round; }
    public String getAnswerText() { return answerText; }
    public Long getJobId() { return jobId; }
    public String getLevel() { return level; }
    public Boolean getSeriousError() { return seriousError; }
    public Boolean getPassed() { return passed; }
    public String getNote() { return note; }
    public String getCorrection() { return correction; }

    public boolean isGraded() {
        return passed != null;
    }
}
