package com.pps.smartenglish.placement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Một lần nghe một đoạn audio trong ca thi (D-265). Mọi thay đổi chạy dưới khóa dòng lượt. */
@Entity
@Table(name = "placement_audio_plays")
public class PlacementAudioPlay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false, updatable = false)
    private Long attemptId;

    @Column(name = "group_id", nullable = false, updatable = false)
    private Long groupId;

    @Column(name = "play_no", nullable = false, updatable = false)
    private int playNo;

    @Column(name = "position_ms", nullable = false)
    private long positionMs;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected PlacementAudioPlay() {}

    public PlacementAudioPlay(Long attemptId, Long groupId, int playNo, Instant startedAt) {
        this.attemptId = attemptId;
        this.groupId = groupId;
        this.playNo = playNo;
        this.startedAt = startedAt;
    }

    public int getPlayNo() { return playNo; }
    public long getPositionMs() { return positionMs; }

    public boolean finished() {
        return finishedAt != null;
    }

    /** Chỉ tiến, không lùi: báo vị trí nhỏ hơn không giúp nghe lại. */
    public void advanceTo(long position) {
        this.positionMs = Math.max(positionMs, position);
    }

    public void finish(Instant now) {
        if (finishedAt == null) {
            this.finishedAt = now;
        }
    }
}
