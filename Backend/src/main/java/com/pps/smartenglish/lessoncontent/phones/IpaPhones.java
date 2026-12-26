package com.pps.smartenglish.lessoncontent.phones;

import java.text.Normalizer;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Pattern;

/**
 * FR-AI-05 (D-242): bộ token âm tiếng Anh của mô hình facebook/wav2vec2-lv-60-espeak-cv-ft, tức các đơn vị âm espeak-ng (en-us,
 * không dấu nhấn) mà phonemizer sinh ra. Danh sách là mọi token xuất hiện trong từ điển espeak-en-us.tsv; mô hình có thêm token
 * của các tiếng khác nhưng không dùng cho tiếng Anh. Chuỗi âm lưu ở lesson_glossary.phones và câu Đọc to từ phải nằm gọn trong bộ này,
 * nếu không engine sẽ từ chối hoặc căn chỉnh với token sai.
 */
public final class IpaPhones {

    /** Sinh lại bằng tools/pronunciation/build_espeak_lexicon.py (dòng cuối in ra bộ token). */
    public static final Set<String> PHONES = Set.of(
            "aɪ", "aɪə", "aɪɚ", "aʊ", "b", "d", "dʒ", "eɪ", "f", "h", "i", "iə", "iː", "iːː", "j", "k", "l", "m", "n", "nʲ",
            "n̩", "o", "oʊ", "oː", "oːɹ", "p", "r", "s", "t", "tʃ", "uː", "v", "w", "x", "z", "æ", "ð", "ŋ", "ɐ", "ɑː", "ɑːɹ",
            "ɑ̃", "ɔ", "ɔɪ", "ɔː", "ɔːɹ", "ɔ̃", "ə", "əl", "ɚ", "ɛ", "ɛɹ", "ɜː", "ɡ", "ɡʲ", "ɪ", "ɪɹ", "ɬ", "ɹ", "ɾ", "ʃ", "ʊ",
            "ʊɹ", "ʌ", "ʒ", "ʔ", "θ", "ᵻ");

    /** Một từ chỉ vài giây ghi âm; chuỗi dài hơn thì mô hình không căn chỉnh nổi (cần số khung ≥ số âm). */
    public static final int MAX_PHONES = 60;
    public static final int MAX_CHARS = 400;

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private IpaPhones() {}

    /**
     * Chuẩn hóa chuỗi âm: dạng Unicode NFC, gộp khoảng trắng; "g" Latin gõ từ bàn phím đổi thành "ɡ" IPA. Rỗng nếu không có âm nào,
     * có âm ngoài bộ token, hoặc vượt {@link #MAX_PHONES} âm / {@link #MAX_CHARS} ký tự.
     */
    public static Optional<String> normalise(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > MAX_CHARS * 2) {
            return Optional.empty();
        }
        String[] tokens = WHITESPACE.split(Normalizer.normalize(raw.strip(), Normalizer.Form.NFC));
        if (tokens.length > MAX_PHONES) {
            return Optional.empty();
        }
        StringJoiner out = new StringJoiner(" ");
        for (String t : tokens) {
            String phone = t.replace('g', 'ɡ');
            if (!PHONES.contains(phone)) {
                return Optional.empty();
            }
            out.add(phone);
        }
        String s = out.toString();
        return s.length() > MAX_CHARS ? Optional.empty() : Optional.of(s);
    }
}
