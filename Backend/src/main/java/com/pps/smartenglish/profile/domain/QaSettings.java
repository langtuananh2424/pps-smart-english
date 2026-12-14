package com.pps.smartenglish.profile.domain;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** #130: bản Q&A đã sửa trong CMS; một dòng id = 1. Không có dòng thì dùng bản mặc định. */
@Entity
@Table(name = "qa_settings")
public class QaSettings {

    @Id
    private Integer id = 1;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private JsonNode content;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "self_level_band", nullable = false)
    private JsonNode selfLevelBand;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected QaSettings() {}

    public QaSettings(JsonNode content, JsonNode selfLevelBand, Long updatedBy, Instant updatedAt) {
        update(content, selfLevelBand, updatedBy, updatedAt);
    }

    public final void update(JsonNode content, JsonNode selfLevelBand, Long updatedBy, Instant updatedAt) {
        this.content = content;
        this.selfLevelBand = selfLevelBand;
        this.updatedBy = updatedBy;
        this.updatedAt = updatedAt;
    }

    public JsonNode getContent() { return content; }
    public JsonNode getSelfLevelBand() { return selfLevelBand; }
    public Instant getUpdatedAt() { return updatedAt; }
}
