package com.pps.smartenglish.suggestion.service;

import com.pps.smartenglish.suggestion.dto.SuggestionDtos.Basis;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/** Strategy: một nguồn cho band hiện tại của học viên; nguồn đứng trước (@Order) thắng (D-56). */
interface BandSource {

    /** skillBands: band từng kỹ năng đã đo (mã kỹ năng của kiểm tra đầu vào); rỗng khi nguồn không đo theo kỹ năng. */
    record Reading(Basis basis, BigDecimal band, Map<String, BigDecimal> skillBands) {

        Reading(Basis basis, BigDecimal band) {
            this(basis, band, Map.of());
        }
    }

    Optional<Reading> read(long userId);
}
