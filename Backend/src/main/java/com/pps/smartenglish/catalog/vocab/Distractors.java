package com.pps.smartenglish.catalog.vocab;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Chọn nhóm thẻ đôi một không gây hai đáp án đúng. */
final class Distractors {

    /** Trần số lần so, để bộ thẻ toàn nghĩa trùng nhau không làm chậm request. */
    private static final int MAX_CHECKS = 20_000;

    private final BiPredicate<VocabCard, VocabCard> compatible;
    private int checks;

    private Distractors(BiPredicate<VocabCard, VocabCard> compatible) {
        this.compatible = compatible;
    }

    /** Thêm vào start tới đủ size thẻ, ưu tiên theo thứ tự candidates; rỗng nếu không đủ. Có quay lui. */
    static List<VocabCard> group(List<VocabCard> start, List<VocabCard> candidates, int size,
                                 BiPredicate<VocabCard, VocabCard> compatible) {
        var chosen = new ArrayList<>(start);
        return new Distractors(compatible).extend(chosen, candidates, 0, size) ? chosen : List.of();
    }

    private boolean extend(List<VocabCard> chosen, List<VocabCard> candidates, int from, int size) {
        if (chosen.size() == size) {
            return true;
        }
        for (int i = from; i < candidates.size() && checks < MAX_CHECKS; i++) {
            var c = candidates.get(i);
            if (chosen.stream().allMatch(x -> fits(x, c))) {
                chosen.add(c);
                if (extend(chosen, candidates, i + 1, size)) {
                    return true;
                }
                chosen.removeLast();
            }
        }
        return false;
    }

    private boolean fits(VocabCard a, VocabCard b) {
        checks++;
        return compatible.test(a, b);
    }
}
