package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Option;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.random.RandomGenerator;

final class Shuffles {

    private Shuffles() {}

    static <T> List<T> shuffled(Collection<T> items, RandomGenerator random) {
        var out = new ArrayList<>(items);
        for (int i = out.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            T t = out.get(i);
            out.set(i, out.get(j));
            out.set(j, t);
        }
        return out;
    }

    /** Mã lựa chọn = vị trí sau khi xáo, bắt đầu từ 1. */
    static <T> List<Option> options(List<T> shuffled, Function<T, String> text, Function<T, Long> image) {
        List<Option> out = new ArrayList<>();
        for (T item : shuffled) {
            out.add(new Option(out.size() + 1, text.apply(item), image.apply(item)));
        }
        return out;
    }
}
