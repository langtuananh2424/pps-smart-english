package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Chỗ duy nhất tách câu và nhóm câu theo chặng: phần tự chấm không bao giờ thấy câu và nhóm của phần Viết, Nói (D-262). */
final class PlacementParts {

    static final String LISTENING = "LISTENING";
    static final String READING = "READING";
    static final String GRAMMAR = "GRAMMAR";
    static final String WRITING = "WRITING";
    static final String SPEAKING = "SPEAKING";
    static final List<String> ALL = List.of(LISTENING, READING, GRAMMAR, WRITING, SPEAKING);
    static final List<String> DEFAULT_ORDER = List.of(SPEAKING, LISTENING, READING, WRITING);

    private PlacementParts() {}

    /** Kỹ năng giáo viên chấm: không tự chấm, không cần bảng band. */
    static boolean manual(String skill) {
        return WRITING.equals(skill) || SPEAKING.equals(skill);
    }

    static QuestionSet auto(QuestionSet set) {
        return filter(set, q -> !manual(q.getSkill()));
    }

    static QuestionSet of(QuestionSet set, String skill) {
        return filter(set, q -> skill.equals(q.getSkill()));
    }

    /** Thứ tự của ca; kỹ năng không có trong đó xếp sau cùng theo thứ tự ALL. */
    static List<String> ordered(String stored) {
        List<String> order = new ArrayList<>(order(stored));
        ALL.stream().filter(skill -> !order.contains(skill)).forEach(order::add);
        return order;
    }

    static List<String> order(String stored) {
        return stored == null || stored.isBlank() ? DEFAULT_ORDER : List.of(stored.split(","));
    }

    /** Chỉ nhóm có câu thuộc chặng và nhóm cha (Part) của chúng. */
    static List<GroupOut> groups(List<GroupOut> all, List<Question> part) {
        Set<Long> used = part.stream().map(Question::getGroupId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> keep = new HashSet<>(used);
        all.stream().filter(g -> used.contains(g.id()) && g.partId() != null).forEach(g -> keep.add(g.partId()));
        return all.stream().filter(g -> keep.contains(g.id())).toList();
    }

    private static QuestionSet filter(QuestionSet set, Predicate<Question> keep) {
        return new QuestionSet(set.questions().stream().filter(keep).toList(), set.choices());
    }
}
