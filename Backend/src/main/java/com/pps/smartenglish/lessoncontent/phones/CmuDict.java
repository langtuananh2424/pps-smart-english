package com.pps.smartenglish.lessoncontent.phones;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * FR-AI-05 (D-237): tra chuỗi âm của cụm từ trong CMUdict (giọng Anh-Mỹ, BSD), bỏ số dấu nhấn cho khớp mô hình (D-236).
 * Không giữ từ điển trong heap (server ít RAM; CMS ghi glossary hiếm): mỗi lần tra đọc lại file theo luồng và chỉ giữ các
 * từ cần. Lớp thuần, không phụ thuộc Spring, để migration V85 dùng chung cách tách từ và đọc file với CMS.
 */
public final class CmuDict implements PronunciationLexicon {

    public static final String RESOURCE = "pronunciation/cmudict.dict";

    /** Ranh giới từ: mọi ký tự không phải chữ, số, nháy đơn (gồm khoảng trắng, gạch nối, dấu câu). */
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}']+");
    /** Tách cụm thành token theo khoảng trắng và gạch nối, giữ dấu chấm, nháy để tra trúng mục như "a.m.", "'em". */
    private static final Pattern TOKEN_SEPARATOR = Pattern.compile("[\\s\\-\u2010-\u2015]+");

    private final Supplier<InputStream> source;

    public CmuDict(Supplier<InputStream> source) {
        this.source = source;
    }

    /** Đọc file từ điển đóng gói trong ứng dụng. */
    public static CmuDict classpath() {
        return new CmuDict(() -> {
            InputStream in = CmuDict.class.getClassLoader().getResourceAsStream(RESOURCE);
            if (in == null) {
                throw new IllegalStateException("Thiếu tài nguyên " + RESOURCE);
            }
            return in;
        });
    }

    /** Các từ để tra, viết thường; nháy đơn ở hai đầu bị bỏ (students' → students), nháy giữa từ giữ (don't). */
    public static List<String> words(String phrase) {
        if (phrase == null) {
            return List.of();
        }
        String s = phrase.replace('\u2019', '\'').toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String token : NON_WORD.split(s)) {
            String w = stripEdgeApostrophes(token);
            if (!w.isEmpty()) {
                out.add(w);
            }
        }
        return out;
    }

    @Override
    public Optional<String> phonesFor(String phrase) {
        if (phrase == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(phonesFor(List.of(phrase)).get(phrase));
    }

    @Override
    public Map<String, String> phonesFor(Collection<String> phrases) {
        Map<String, List<Token>> tokensOf = new LinkedHashMap<>();
        Set<String> needed = new HashSet<>();
        for (String p : phrases) {
            List<Token> ts = tokens(p);
            if (!ts.isEmpty()) {
                tokensOf.put(p, ts);
                ts.forEach(t -> {
                    needed.add(t.exact());
                    needed.addAll(t.words());
                });
            }
        }
        if (needed.isEmpty()) {
            return Map.of();
        }
        Map<String, String> found = lookupWords(needed);
        Map<String, String> out = new HashMap<>();
        tokensOf.forEach((phrase, ts) -> join(ts, found).ifPresent(v -> out.put(phrase, v)));
        return out;
    }

    /**
     * Mỗi token tra nguyên dạng trước (CMUdict có "a.m.", "'em", "'cause" với cách đọc riêng), không có mới bỏ dấu câu
     * và tra từng từ của nó (students', → students). Cả hai dạng cùng vào một lượt đọc file.
     */
    private static List<Token> tokens(String phrase) {
        if (phrase == null) {
            return List.of();
        }
        String s = phrase.replace('\u2019', '\'').toLowerCase(Locale.ROOT);
        List<Token> out = new ArrayList<>();
        for (String raw : TOKEN_SEPARATOR.split(s.strip())) {
            List<String> ws = words(raw);
            if (!ws.isEmpty()) {
                out.add(new Token(raw, ws));
            }
        }
        return out;
    }

    private record Token(String exact, List<String> words) {}

    /** Một lượt đọc file: phát âm đầu tiên của mỗi từ cần (bỏ dòng "từ(2)", bỏ chú thích sau #), đã bỏ dấu nhấn. */
    public Map<String, String> lookupWords(Set<String> needed) {
        Map<String, String> found = new HashMap<>();
        try (var reader = new BufferedReader(new InputStreamReader(source.get(), StandardCharsets.UTF_8))) {
            String line;
            while (found.size() < needed.size() && (line = reader.readLine()) != null) {
                accept(line, needed, found);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được từ điển phát âm", e);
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
        ArpabetPhones.normalise(s.substring(sp)).ifPresent(p -> found.put(word, p));
    }

    /** Ghép âm các token; thiếu một từ là bỏ cả cụm, vì chấm trên chuỗi âm thiếu sẽ cho điểm sai. */
    private static Optional<String> join(List<Token> tokens, Map<String, String> found) {
        StringJoiner out = new StringJoiner(" ");
        for (Token t : tokens) {
            String exact = found.get(t.exact());
            if (exact != null) {
                out.add(exact);
                continue;
            }
            for (String w : t.words()) {
                String p = found.get(w);
                if (p == null) {
                    return Optional.empty();
                }
                out.add(p);
            }
        }
        return ArpabetPhones.normalise(out.toString());
    }

    private static int firstWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String stripEdgeApostrophes(String token) {
        int from = 0;
        int to = token.length();
        while (from < to && token.charAt(from) == '\'') {
            from++;
        }
        while (to > from && token.charAt(to - 1) == '\'') {
            to--;
        }
        return token.substring(from, to);
    }
}
