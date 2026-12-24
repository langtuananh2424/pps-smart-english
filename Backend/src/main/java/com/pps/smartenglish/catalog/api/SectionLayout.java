package com.pps.smartenglish.catalog.api;

import static com.pps.smartenglish.catalog.dto.SectionDtos.BANK;
import static com.pps.smartenglish.catalog.dto.SectionDtos.FLASHCARD;
import static com.pps.smartenglish.catalog.dto.SectionDtos.LESSON;

import com.pps.smartenglish.catalog.dto.SectionDtos.ItemRef;
import com.pps.smartenglish.catalog.dto.SectionDtos.SectionNode;
import com.pps.smartenglish.catalog.domain.PracticeSkill;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ghép bài giảng và bộ bài tập vào các phần của MỘT topic (FR-LMS-06). Dùng chung cho cây CMS, lộ trình và danh mục
 * nên ba nơi không lệch nhau. Người gọi chỉ đưa vào những mục cần hiển thị.
 */
public final class SectionLayout {

    /** Bài giảng hoặc bộ bài tập xếp được vào phần. */
    public interface Item {
        Long getId();
        Long getSectionId();
        int getSortOrder();
    }

    public interface Part {
        Long getId();
        String getTitle();
        PracticeSkill getSkill();
    }

    /** sections: kể cả phần rỗng; unsectioned: mục chưa xếp phần. */
    public record Grouped(List<SectionNode> sections, List<ItemRef> unsectioned) {}

    private record Entry(ItemRef ref, Long sectionId, int sortOrder) {}

    private static final Comparator<Entry> ORDER = Comparator.comparingInt(Entry::sortOrder)
            .thenComparingInt(e -> switch (e.ref().kind()) {
                case LESSON -> 0;
                case BANK -> 1;
                default -> 2;
            }).thenComparing(e -> e.ref().id());

    private SectionLayout() {}

    public static Grouped group(List<? extends Part> sections, List<? extends Item> lessons,
                                List<? extends Item> banks) {
        return group(sections, lessons, banks, List.of());
    }

    public static Grouped group(List<? extends Part> sections, List<? extends Item> lessons,
                                List<? extends Item> banks, List<? extends Item> flashcards) {
        List<Entry> lessonEntries = lessons.stream()
                .map(l -> new Entry(new ItemRef(LESSON, l.getId()), l.getSectionId(), l.getSortOrder())).toList();
        List<Entry> bankEntries = banks.stream()
                .map(b -> new Entry(new ItemRef(BANK, b.getId()), b.getSectionId(), b.getSortOrder())).toList();
        List<Entry> cardEntries = flashcards.stream()
                .map(f -> new Entry(new ItemRef(FLASHCARD, f.getId()), f.getSectionId(), f.getSortOrder())).toList();
        Map<Long, List<Entry>> bySection = new LinkedHashMap<>();
        sections.forEach(s -> bySection.put(s.getId(), new ArrayList<>()));
        List<Entry> loose = new ArrayList<>();
        for (var e : concat(concat(lessonEntries, bankEntries), cardEntries)) {
            var target = e.sectionId() == null ? null : bySection.get(e.sectionId());
            (target == null ? loose : target).add(e);
        }
        List<SectionNode> nodes = sections.stream().map(s -> new SectionNode(s.getId(), s.getTitle(), s.getSkill(),
                refs(bySection.get(s.getId()), ORDER))).toList();
        // topic chưa chia phần: hiển thị như cũ, bài giảng theo thứ tự rồi bộ bài tập theo id
        List<ItemRef> unsectioned = sections.isEmpty() && flashcards.isEmpty()
                ? concat(refs(lessonEntries, ORDER), refs(bankEntries, Comparator.comparing(e -> e.ref().id())))
                : refs(loose, ORDER);
        return new Grouped(nodes, unsectioned);
    }

    /**
     * Cho học viên và khách: bỏ phần không còn mục hiển thị; mục chưa xếp phần dồn vào nhóm cuối (id, title, skill null)
     * khi topic còn ít nhất một phần hiển thị. Topic không chia phần trả danh sách rỗng.
     */
    public static List<SectionNode> visible(List<? extends Part> sections, List<? extends Item> lessons,
                                List<? extends Item> banks) {
        return visible(sections, lessons, banks, List.of());
    }

    public static List<SectionNode> visible(List<? extends Part> sections, List<? extends Item> lessons,
                                           List<? extends Item> banks, List<? extends Item> flashcards) {
        if (sections.isEmpty() && flashcards.isEmpty()) {
            return List.of();
        }
        var grouped = group(sections, lessons, banks, flashcards);
        List<SectionNode> shown = new ArrayList<>(grouped.sections().stream().filter(s -> !s.items().isEmpty()).toList());
        if ((!shown.isEmpty() || !flashcards.isEmpty()) && !grouped.unsectioned().isEmpty()) {
            shown.add(new SectionNode(null, null, null, grouped.unsectioned()));
        }
        return shown;
    }

    private static List<ItemRef> refs(List<Entry> entries, Comparator<Entry> order) {
        return entries.stream().sorted(order).map(Entry::ref).toList();
    }

    private static <T> List<T> concat(List<T> a, List<T> b) {
        List<T> all = new ArrayList<>(a);
        all.addAll(b);
        return all;
    }
}
