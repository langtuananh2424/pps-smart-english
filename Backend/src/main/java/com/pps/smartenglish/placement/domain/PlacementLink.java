package com.pps.smartenglish.placement.domain;

import com.pps.smartenglish.shared.domain.Auditable;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.DynamicUpdate;

/** Link làm đủ kỹ năng (D-262). Chỉ lưu hash của mã; used_count tăng bằng UPDATE có điều kiện nên entity không tự ghi đè. */
@Entity
@Table(name = "placement_links")
@DynamicUpdate
public class PlacementLink extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private Long bankId;

    /** 0 = không giới hạn. */
    @Column(name = "max_uses", nullable = false, updatable = false)
    private int maxUses;

    @Column(name = "used_count", nullable = false, updatable = false)
    private int usedCount;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(length = 500, updatable = false)
    private String note;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    protected PlacementLink() {}

    public PlacementLink(String tokenHash, Long bankId, int maxUses, Instant expiresAt, String note, Long createdBy) {
        this.tokenHash = tokenHash;
        this.bankId = bankId;
        this.maxUses = maxUses;
        this.expiresAt = expiresAt;
        this.note = note;
        this.createdBy = createdBy;
    }

    public Long getId() { return id; }
    public Long getBankId() { return bankId; }
    public int getMaxUses() { return maxUses; }
    public int getUsedCount() { return usedCount; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public String getNote() { return note; }

    public boolean usable(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now) && (maxUses == 0 || usedCount < maxUses);
    }

    /** Giữ thời điểm thu hồi đầu tiên. */
    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }
}
