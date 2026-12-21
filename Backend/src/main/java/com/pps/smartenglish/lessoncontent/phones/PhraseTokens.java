package com.pps.smartenglish.lessoncontent.phones;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tách cụm từ thành các từ để tra từ điển phát âm. Dùng chung cho CMUdict (D-237, D-241) và từ điển espeak (D-242) để hai bên tách
 * từ như nhau: cụm tra được ở bên này thì bên kia cũng tra theo đúng các từ đó.
 */
final class PhraseTokens {

    /** Ranh giới từ: mọi ký tự không phải chữ, số, nháy đơn (gồm khoảng trắng, gạch nối, dấu câu). */
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}']+");
    /** Tách cụm thành token theo khoảng trắng và gạch nối, giữ dấu chấm, nháy để tra trúng mục như "a.m.", "'em". */
    private static final Pattern TOKEN_SEPARATOR = Pattern.compile("[\\s\\-\u2010-\u2015]+");

    /** Một token của cụm: dạng nguyên (tra trước) và các từ của nó khi bỏ dấu câu (tra khi dạng nguyên không có). */
    record Token(String exact, List<String> words) {}

    private PhraseTokens() {}

    /** Các từ để tra, viết thường; nháy đơn ở hai đầu bị bỏ (students' → students), nháy giữa từ giữ (don't). */
    static List<String> words(String phrase) {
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

    /** Token của từng cụm; cụm không có từ nào thì không có trong kết quả. */
    static Map<String, List<Token>> of(Collection<String> phrases) {
        Map<String, List<Token>> out = new LinkedHashMap<>();
        for (String p : phrases) {
            List<Token> ts = tokens(p);
            if (!ts.isEmpty()) {
                out.put(p, ts);
            }
        }
        return out;
    }

    /** Mọi dạng cần tra (nguyên dạng và từng từ), để cả hai vào cùng một lượt đọc file. */
    static Set<String> needed(Map<String, List<Token>> tokensOf) {
        Set<String> needed = new HashSet<>();
        tokensOf.values().forEach(ts -> ts.forEach(t -> {
            needed.add(t.exact());
            needed.addAll(t.words());
        }));
        return needed;
    }

    /** Chuỗi âm của từng từ theo thứ tự; thiếu một từ là rỗng cả cụm, vì chấm trên chuỗi âm thiếu sẽ cho điểm sai. */
    static Optional<List<String>> perWord(List<Token> tokens, Map<String, String> found) {
        List<String> out = new ArrayList<>();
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
        return Optional.of(out);
    }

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
