package com.pps.smartenglish.placement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "placement_level_rules")
public class PlacementLevelRule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bank_id")
    private Long bankId;

    private String skill;

    @Column(name = "min_percent")
    private int minPercent;

    @Enumerated(EnumType.STRING)
    @Column(length = 8, nullable = false)
    private CefrLevel level;

    protected PlacementLevelRule() {}

    /** bankId null = bảng CEFR chung. */
    public PlacementLevelRule(Long bankId, String skill, int minPercent, CefrLevel level) {
        this.bankId = bankId;
        this.skill = skill;
        this.minPercent = minPercent;
        this.level = level;
    }

    public Long getBankId() { return bankId; }
    public String getSkill() { return skill; }
    public int getMinPercent() { return minPercent; }
    public CefrLevel getLevel() { return level; }
}
