package com.pps.smartenglish.lessoncontent.phones;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * FR-AI-05 (D-237): tra chuỗi âm của cụm từ trong CMUdict (giọng Anh-Mỹ, BSD), bỏ số dấu nhấn cho khớp mô hình (D-236); bản còn
 * dấu nhấn đi kèm để hiển thị phiên âm IPA (D-241).
 * Không giữ từ điển trong heap (server ít RAM; CMS ghi glossary hiếm): mỗi lần tra đọc lại file theo luồng và chỉ giữ các
 * từ cần. Lớp thuần, không phụ thuộc Spring, để migration V85 dùng chung cách tách từ và đọc file với CMS.
 */
public final class CmuDict implements PronunciationLexicon {

    public static final String RESOURCE = "pronunciation/cmudict.dict";

    private final Supplier<InputStream> source;

    public CmuDict(Supplier<InputStream> source) {
        this.source = source;
    }

    /** Đọc file từ điển đóng gói trong ứng dụng. */
    public static CmuDict classpath() {
        return new CmuDict(() -> {
            InputStream in = CmuDict.class.getClassLoader().getResourceAsStream(RESOURCE);
            if (in == null) {
                throw new IllegalStateException("Missing resource " + RESOURCE);
            }
            return in;
        });
    }

    /** Các từ để tra, viết thường; nháy đơn ở hai đầu bị bỏ (students' → students), nháy giữa từ giữ (don't). */
    public static List<String> words(String phrase) {
        return PhraseTokens.words(phrase);
    }

    @Override
    public Map<String, Pronunciation> pronunciationsFor(Collection<String> phrases) {
        Map<String, List<PhraseTokens.Token>> tokensOf = PhraseTokens.of(phrases);
        Set<String> needed = PhraseTokens.needed(tokensOf);
        if (needed.isEmpty()) {
            return Map.of();
        }
        Map<String, String> found = lookupWords(needed);
        Map<String, Pronunciation> out = new HashMap<>();
        tokensOf.forEach((phrase, ts) -> join(ts, found).ifPresent(v -> out.put(phrase, v)));
        return out;
    }

    /** Một lượt đọc file: phát âm đầu tiên của mỗi từ cần (bỏ dòng "từ(2)", bỏ chú thích sau #), còn nguyên số dấu nhấn (D-241). */
    public Map<String, String> lookupWords(Set<String> needed) {
        Map<String, String> found = new HashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(source.get(), StandardCharsets.UTF_8))) {
            String line;
            while (found.size() < needed.size() && (line = reader.readLine()) != null) {
                accept(line, needed, found);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the pronunciation dictionary", e);
        }
        return found;
    }

    private static void accept(String line, Set<String> needed, Map<String, String> found) {
        int hash = line.indexOf('#');
        String s = (hash >= 0 ? line.substring(0, hash) : line).strip();
        if (s.isEmpty() || s.startsWith(";;;")) {
            return;
        }
        int sp = firstWhitespace(s);
        if (sp < 0) {
            return;
        }
        String word = s.substring(0, sp).toLowerCase(Locale.ROOT);
        if (word.indexOf('(') >= 0 || !needed.contains(word) || found.containsKey(word)) {
            return;
        }
        StressedPhones.normalise(s.substring(sp)).ifPresent(p -> found.put(word, p));
    }

    /** Ghép âm các token, mỗi từ một nhóm; thiếu một từ là bỏ cả cụm, vì chấm trên chuỗi âm thiếu sẽ cho điểm sai. */
    private static Optional<Pronunciation> join(List<PhraseTokens.Token> tokens, Map<String, String> found) {
        return PhraseTokens.perWord(tokens, found).flatMap(StressedPhones::join)
                .flatMap(stressed -> StressedPhones.toPhones(stressed).map(phones -> new Pronunciation(phones, stressed)));
    }

    private static int firstWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
