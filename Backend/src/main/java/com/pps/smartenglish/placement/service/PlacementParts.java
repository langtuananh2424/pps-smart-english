package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.service.QuestionSet;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Chỗ duy nhất tách câu và nhóm câu theo chặng: phần tự chấm không bao giờ thấy câu và nhóm của phần Viết (D-262). */
final class PlacementParts {

    static final String WRITING = "WRITING";
    private static final String SPEAKING = "SPEAKING";

    private PlacementParts() {}

    /** Kỹ năng giáo viên chấm: không tự chấm, không cần bảng band. */
    static boolean manual(String skill) {
        return WRITING.equals(skill) || SPEAKING.equals(skill);
    }

    static QuestionSet auto(QuestionSet set) {
        return filter(set, q -> !manual(q.getSkill()));
    }

    static QuestionSet writing(QuestionSet set) {
        return filter(set, q -> WRITING.equals(q.getSkill()));
    }

    /**
     * Nhóm của phần tự chấm. Đề không có phần Viết thì giữ nguyên mọi nhóm; có thì chỉ giữ nhóm của phần tự chấm, để bài đọc
     * hay hình của phần Viết không lộ.
     */
    static List<GroupOut> autoGroups(List<GroupOut> all, QuestionSet whole) {
        return whole.questions().stream().noneMatch(q -> manual(q.getSkill())) ? all : groups(all, auto(whole).questions());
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
