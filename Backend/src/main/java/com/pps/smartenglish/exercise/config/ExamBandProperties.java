package com.pps.smartenglish.exercise.config;

import java.math.BigDecimal;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.exam-band")
public record ExamBandProperties(List<BigDecimal> writingDefault) {

    private static final BigDecimal MAX_PERCENT = BigDecimal.valueOf(100);

    public ExamBandProperties {
        if (writingDefault == null || writingDefault.size() != 19) {
            throw new IllegalArgumentException("app.exam-band.writing-default cần 19 ngưỡng cho band 0 đến 9");
        }
        BigDecimal previous = BigDecimal.valueOf(-1);
        for (BigDecimal threshold : writingDefault) {
            if (threshold == null || threshold.signum() < 0 || threshold.compareTo(previous) <= 0
                    || threshold.compareTo(MAX_PERCENT) > 0 || threshold.stripTrailingZeros().scale() > 0) {
                throw new IllegalArgumentException("app.exam-band.writing-default cần ngưỡng nguyên tăng nghiêm ngặt trong khoảng 0–100%");
            }
            previous = threshold;
        }
        if (writingDefault.getFirst().signum() != 0) {
            throw new IllegalArgumentException("app.exam-band.writing-default phải bắt đầu từ 0%");
        }
        writingDefault = List.copyOf(writingDefault);
    }

    public NavigableMap<Integer, BigDecimal> writingTable() {
        NavigableMap<Integer, BigDecimal> table = new TreeMap<>();
        for (int i = 0; i < writingDefault.size(); i++) {
            table.put(writingDefault.get(i).intValueExact(), BigDecimal.valueOf(i * 5L, 1));
        }
        return table;
    }
}
