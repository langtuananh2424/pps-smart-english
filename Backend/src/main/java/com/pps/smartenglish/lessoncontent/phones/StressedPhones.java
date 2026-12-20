package com.pps.smartenglish.lessoncontent.phones;

import java.util.Locale;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/**
 * D-241: chuỗi âm có dấu nhấn để hiển thị phiên âm IPA ("HH AH0 L OW1 | W ER1 L D"). Mỗi âm thuộc bộ 39 âm, nguyên âm có thể kèm
 * số dấu nhấn 0/1/2 như CMUdict, các từ cách nhau " | " để web đặt dấu nhấn đúng âm tiết từng từ. Chuỗi chấm (phones) không đổi:
 * bỏ số và dấu tách của chuỗi này phải ra đúng phones, nên hai chuỗi không lệch nhau được.
 */
public final class StressedPhones {

    public static final String WORD_SEPARATOR = "|";
    /** phones tối đa 400 ký tự; thêm số dấu nhấn và dấu tách từ vẫn dưới mức này. */
    public static final int MAX_CHARS = 600;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern TOKEN = Pattern.compile("([A-Z]+)([012]?)");

    private StressedPhones() {}

    /** Chuẩn hóa: viết hoa, gộp khoảng trắng, " | " giữa hai từ. Rỗng nếu có âm lạ, số dấu nhấn sai, dấu tách thừa hoặc quá dài. */
    public static Optional<String> normalise(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_CHARS * 2) {
            return Optional.empty();
        }
        StringJoiner out = new StringJoiner(" ");
        boolean wordOpen = false;
        int phones = 0;
        for (String t : WHITESPACE.split(raw.strip())) {
            if (t.equals(WORD_SEPARATOR)) {
                if (!wordOpen) {
                    return Optional.empty();
                }
                out.add(t);
                wordOpen = false;
                continue;
            }
            var m = TOKEN.matcher(t.toUpperCase(Locale.ROOT));
            if (!m.matches() || !ArpabetPhones.PHONES.contains(m.group(1))) {
                return Optional.empty();
            }
            out.add(m.group(0));
            wordOpen = true;
            phones++;
        }
        String s = out.toString();
        return wordOpen && phones <= ArpabetPhones.MAX_PHONES && s.length() <= MAX_CHARS ? Optional.of(s) : Optional.empty();
    }

    /** Ghép các từ đã chuẩn hóa thành một chuỗi. */
    public static Optional<String> join(Iterable<String> words) {
        StringJoiner out = new StringJoiner(" " + WORD_SEPARATOR + " ");
        words.forEach(out::add);
        return normalise(out.toString());
    }

    /** Bỏ số dấu nhấn và dấu tách từ: ra chuỗi âm dùng để chấm. */
    public static Optional<String> toPhones(String stressed) {
        return stressed == null ? Optional.empty() : ArpabetPhones.normalise(stressed.replace(WORD_SEPARATOR, " "));
    }

    /**
     * Chuỗi có dấu nhấn đi kèm phones đã chốt. Ưu tiên bản của từ điển nếu nó khớp phones (giữ được ranh giới từ, kể cả khi
     * Biên tập viên lưu lại đúng chuỗi từ điển đã điền); không thì lấy dấu nhấn người soạn gõ (HH AH0 L OW1); không có dấu nhấn
     * nào thì null, web dựng IPA không dấu nhấn từ phones.
     */
    public static String resolve(String phones, Pronunciation fromDictionary, String typed) {
        if (phones == null) {
            return null;
        }
        if (fromDictionary != null && fromDictionary.stressedPhones() != null && phones.equals(fromDictionary.phones())) {
            return fromDictionary.stressedPhones();
        }
        return normalise(typed)
                .filter(s -> s.chars().anyMatch(Character::isDigit))
                .filter(s -> toPhones(s).map(phones::equals).orElse(false))
                .orElse(null);
    }
}
