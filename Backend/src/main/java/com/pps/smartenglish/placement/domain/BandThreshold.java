package com.pps.smartenglish.placement.domain;

import java.math.BigDecimal;

/** Một mốc % → band, chung cho bảng chung và bảng riêng của đề. */
public interface BandThreshold {
    String getSkill();
    int getMinPercent();
    BigDecimal getBand();
}
