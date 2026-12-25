package com.pps.smartenglish.placement.domain;

import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Ca thi Viết, Nói (D-262). Sức chứa được kiểm dưới khóa dòng ca. */
@Entity
@Table(name = "placement_sessions")
public class PlacementSession extends Auditable {

    public static final String OPEN = "OPEN";
    public static final String CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "entry_until", nullable = false)
    private Instant entryUntil;

    @Column(nullable = false)
    private int capacity;

    @Column(nullable = false, length = 10)
    private String status = OPEN;

    /** Link phòng Nói dùng chung cho ca; chỉ tới người làm bài qua lời mời. */
    @Column(name = "room_url", length = 500)
    private String roomUrl;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    protected PlacementSession() {}

    public PlacementSession(Instant startsAt, Instant entryUntil, int capacity, Long createdBy) {
        this.createdBy = createdBy;
        reschedule(startsAt, entryUntil, capacity);
    }

    public Long getId() { return id; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEntryUntil() { return entryUntil; }
    public int getCapacity() { return capacity; }
    public String getStatus() { return status; }

    public String getRoomUrl() { return roomUrl; }

    public void changeRoom(String roomUrl) {
        this.roomUrl = roomUrl;
    }

    public boolean cancelled() {
        return CANCELLED.equals(status);
    }

    /** Còn chọn được: chưa hủy và chưa hết hạn vào (kể cả đang trong giờ vào). */
    public boolean selectable(Instant now) {
        return !cancelled() && !now.isAfter(entryUntil);
    }

    public void reschedule(Instant startsAt, Instant entryUntil, int capacity) {
        this.startsAt = startsAt;
        this.entryUntil = entryUntil;
        this.capacity = capacity;
    }

    public void cancel() {
        this.status = CANCELLED;
    }
}
