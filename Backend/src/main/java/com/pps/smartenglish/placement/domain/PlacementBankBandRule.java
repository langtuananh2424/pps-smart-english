package com.pps.smartenglish.placement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Mốc quy đổi riêng của một đề đầu vào IELTS (D-267). */
@Entity
@Table(name = "placement_bank_band_rules")
public class PlacementBankBandRule implements BandThreshold {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "bank_id", nullable = false)
    private Long bankId;

    private String skill;

    @Column(name = "min_percent")
    private int minPercent;

    private BigDecimal band;

    protected PlacementBankBandRule() {}

    public PlacementBankBandRule(long bankId, String skill, int minPercent, BigDecimal band) {
        this.bankId = bankId;
        this.skill = skill;
        this.minPercent = minPercent;
        this.band = band;
    }

    public Long getBankId() { return bankId; }
    @Override public String getSkill() { return skill; }
    @Override public int getMinPercent() { return minPercent; }
    @Override public BigDecimal getBand() { return band; }
}
