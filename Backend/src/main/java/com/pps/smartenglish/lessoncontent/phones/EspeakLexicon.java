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
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * FR-AI-05 (D-242): chuỗi âm chấm điểm theo espeak-ng en-us, cùng cách speaking engine sinh chuỗi âm chuẩn nên khớp token của mô hình
 * lv-60. Từ điển dựng sẵn một lần bằng tools/pronunciation/build_espeak_lexicon.py trên danh sách từ của CMUdict, không chạy espeak lúc
 * chạy (system-design 5.9). Như CmuDict: không giữ trong heap, mỗi lần tra đọc lại file theo luồng; lớp thuần để migration dùng chung.
 */
public final class EspeakLexicon {

    public static final String RESOURCE = "pronunciation/espeak-en-us.tsv";

    private final Supplier<InputStream> source;

    public EspeakLexicon(Supplier<InputStream> source) {
        this.source = source;
    }

    public static EspeakLexicon classpath() {
        return new EspeakLexicon(() -> {
            InputStream in = EspeakLexicon.class.getClassLoader().getResourceAsStream(RESOURCE);
            if (in == null) {
                throw new IllegalStateException("Missing resource " + RESOURCE);
            }
            return in;
        });
    }

    /** Chuỗi token của từng cụm (các từ nối bằng một dấu cách); cụm có từ không tra được thì không có trong kết quả. */
    public Map<String, String> phonesFor(Collection<String> phrases) {
        Map<String, List<PhraseTokens.Token>> tokensOf = PhraseTokens.of(phrases);
        Set<String> needed = PhraseTokens.needed(tokensOf);
        if (needed.isEmpty()) {
            return Map.of();
        }
        Map<String, String> found = lookupWords(needed);
        Map<String, String> out = new HashMap<>();
        tokensOf.forEach((phrase, ts) -> PhraseTokens.perWord(ts, found)
                .flatMap(words -> IpaPhones.normalise(String.join(" ", words)))
                .ifPresent(p -> out.put(phrase, p)));
        return out;
    }

    /** Một lượt đọc file TSV "từ<TAB>token token…"; bỏ dòng chú thích #. */
    Map<String, String> lookupWords(Set<String> needed) {
        Map<String, String> found = new HashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(source.get(), StandardCharsets.UTF_8))) {
            String line;
            while (found.size() < needed.size() && (line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0 || line.startsWith("#")) {
                    continue;
                }
                String word = line.substring(0, tab);
                if (needed.contains(word) && !found.containsKey(word)) {
                    found.put(word, line.substring(tab + 1).strip());
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the espeak pronunciation lexicon", e);
        }
        return found;
    }
}
