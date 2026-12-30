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

/**
 * Ca thi (D-263): một link làm bài và một link phòng. Tra theo hash; token đọc lại được chỉ để dựng url cho người soạn.
 * used_count tăng bằng UPDATE có điều kiện nên entity không tự ghi đè.
 */
@Entity
@Table(name = "placement_links")
@DynamicUpdate
public class PlacementLink extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    /** Trống với link tạo trước D-263. */
    @Column(length = 64, updatable = false)
    private String token;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private Long bankId;

    /** 0 = không giới hạn. */
    @Column(name = "max_uses", nullable = false)
    private int maxUses;

    @Column(name = "used_count", nullable = false, updatable = false)
    private int usedCount;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    /** Đóng ca. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    /** Tên ca. */
    @Column(name = "note", length = 500)
    private String name;

    @Column(name = "room_url", length = 500)
    private String roomUrl;

    /** Danh sách kỹ năng cách nhau dấu phẩy; trống = mặc định. */
    @Column(name = "skill_order", length = 100)
    private String skillOrder;

    /** Kỹ năng của ca cách nhau dấu phẩy (D-269); trống = đủ, kể cả kỹ năng thêm vào đề sau này. */
    @Column(length = 100)
    private String skills;

    /** Số lần nghe mỗi đoạn; null = mặc định cấu hình, 0 = không giới hạn. */
    @Column(name = "listen_limit")
    private Integer listenLimit;

    @Column(name = "created_by", nullable = false, updatable = false)
    private Long createdBy;

    protected PlacementLink() {}

    public PlacementLink(String tokenHash, String token, Long bankId, Long createdBy) {
        this.tokenHash = tokenHash;
        this.token = token;
        this.bankId = bankId;
        this.createdBy = createdBy;
    }

    public Long getId() { return id; }
    public String getToken() { return token; }
    public Long getBankId() { return bankId; }
    public int getMaxUses() { return maxUses; }
    public int getUsedCount() { return usedCount; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public String getName() { return name; }
    public String getRoomUrl() { return roomUrl; }
    public String getSkillOrder() { return skillOrder; }
    public Integer getListenLimit() { return listenLimit; }
    public String getSkills() { return skills; }

    public void configure(String name, int maxUses, Instant expiresAt, String skillOrder) {
        this.name = name;
        this.maxUses = maxUses;
        this.expiresAt = expiresAt;
        this.skillOrder = skillOrder;
    }

    public void chooseSkills(String skills) {
        this.skills = skills;
    }

    public void limitListening(int listenLimit) {
        this.listenLimit = listenLimit;
    }

    public void changeRoom(String roomUrl) {
        this.roomUrl = roomUrl;
    }

    public boolean usable(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now) && (maxUses == 0 || usedCount < maxUses);
    }

    /** Giữ thời điểm đóng đầu tiên. */
    public void close(Instant now) {
        if (revokedAt == null) {
            revokedAt = now;
        }
    }

    @Override
    public String toString() {
        return "PlacementLink[id=" + id + "]";
    }
}
