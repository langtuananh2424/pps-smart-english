package com.pps.smartenglish.lessoncontent.phones;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/**
 * FR-AI-05 (D-236, D-237): bộ 39 âm ARPAbet không dấu nhấn của mô hình Charsiu. Chuỗi âm lưu ở lesson_glossary.phones phải
 * nằm gọn trong bộ này, nếu không web sẽ căn chỉnh với token mô hình không có và cho điểm sai mà không ai hay.
 */
public final class ArpabetPhones {

    public static final Set<String> PHONES = Set.of(
            "AA", "AE", "AH", "AO", "AW", "AY", "B", "CH", "D", "DH", "EH", "ER", "EY", "F", "G", "HH", "IH", "IY", "JH", "K",
            "L", "M", "N", "NG", "OW", "OY", "P", "R", "S", "SH", "T", "TH", "UH", "UW", "V", "W", "Y", "Z", "ZH");

    /** Một từ chỉ vài giây ghi âm; chuỗi dài hơn thì mô hình không căn chỉnh nổi (cần số khung ≥ số âm). */
    public static final int MAX_PHONES = 60;
    public static final int MAX_CHARS = 400;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern STRESS = Pattern.compile("[012]$");

    private ArpabetPhones() {}

    /**
     * Chuẩn hóa chuỗi âm: viết hoa, bỏ số dấu nhấn cuối mỗi âm (AH0 → AH), gộp khoảng trắng.
     * Rỗng nếu không có âm nào, có âm ngoài bộ 39 âm, hoặc vượt {@link #MAX_PHONES} âm / {@link #MAX_CHARS} ký tự.
     */
    public static Optional<String> normalise(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_CHARS * 2) {
            return Optional.empty();
        }
        String[] tokens = WHITESPACE.split(raw.strip());
        if (tokens.length > MAX_PHONES) {
            return Optional.empty();
        }
        StringJoiner out = new StringJoiner(" ");
        for (String t : tokens) {
            String phone = STRESS.matcher(t.toUpperCase(Locale.ROOT)).replaceFirst("");
            if (!PHONES.contains(phone)) {
                return Optional.empty();
            }
            out.add(phone);
        }
        String s = out.toString();
        return s.length() > MAX_CHARS ? Optional.empty() : Optional.of(s);
    }
}
