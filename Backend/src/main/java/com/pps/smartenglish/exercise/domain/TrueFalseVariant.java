package com.pps.smartenglish.exercise.domain;

import java.util.List;

public enum TrueFalseVariant {
    TF("Đúng / Sai", "TRUE", "FALSE"),
    TFNG("True / False / Not Given", "TRUE", "FALSE", "NOT_GIVEN"),
    YNNG("Yes / No / Not Given", "YES", "NO", "NOT_GIVEN");

    private final String label;
    private final List<String> values;

    TrueFalseVariant(String label, String... values) {
        this.label = label;
        this.values = List.of(values);
    }

    public String label() { return label; }

    public List<String> options() { return values; }

    public static TrueFalseVariant fromCode(String code) {
        return switch (code) {
            case "TF" -> TF;
            case "TFNG" -> TFNG;
            case "YNNG" -> YNNG;
            case null, default -> null;
        };
    }
}
