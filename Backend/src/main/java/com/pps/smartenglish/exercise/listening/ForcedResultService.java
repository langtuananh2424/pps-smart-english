package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.StudentAnswer;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedPartsView;
import com.pps.smartenglish.exercise.listening.ListeningDtos.ForcedResult;
import com.pps.smartenglish.exercise.listening.ListeningDtos.HardQuestion;
import com.pps.smartenglish.exercise.listening.ListeningDtos.PartResult;
import com.pps.smartenglish.exercise.listening.ListeningDtos.RuleView;
import com.pps.smartenglish.exercise.listening.ListeningStatsRepository.WrongCount;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.service.AttemptModes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FR-EX-10, D-136, D-210, D-224: kết quả Luyện ép. Chỉ số câu đúng (lượt này, từng part) và đã đạt ngưỡng chưa (tích lũy qua các lượt);
 * không đáp án, không đúng/sai từng câu. Đạt hay không chỉ để thông báo, KHÔNG mở khóa gì và không chặn học tuần tự (D-136).
 * Mỗi part đếm lượt riêng: part CÓ audio đủ hintEveryN lượt thì kèm danh sách câu sai nhiều của part đó để học viên chọn xem script.
 */
@Service
public class ForcedResultService {

    private final ForcedRules rules;
    private final ListeningStatsRepository stats;
    private final QuestionGroupRepository groups;
    private final AttemptModes modes;

    ForcedResultService(ForcedRules rules, ListeningStatsRepository stats, QuestionGroupRepository groups, AttemptModes modes) {
        this.rules = rules;
        this.stats = stats;
        this.groups = groups;
        this.modes = modes;
    }

    @Transactional(readOnly = true)
    public ForcedResult summary(StudentAttempt a, List<Question> questions, List<StudentAnswer> answers) {
        RuleView rule = rules.forAttempt(a);
        Set<Long> right = new HashSet<>();
        answers.stream().filter(s -> Boolean.TRUE.equals(s.getCorrect())).forEach(s -> right.add(s.getQuestionId()));
        int total = questions.size();
        int correct = (int) questions.stream().filter(q -> right.contains(q.getId())).count();

        Map<Long, QuestionGroup> bankGroups = bankGroups(a.getBankId());
        Map<Long, ForcedPass.Part> now = new HashMap<>(); // khóa null = câu không nhóm
        for (Question q : questions) {
            now.merge(partOf(q, bankGroups), new ForcedPass.Part(right.contains(q.getId()) ? 1 : 0, 1),
                    (x, y) -> new ForcedPass.Part(x.correct() + y.correct(), x.total() + y.total()));
        }
        var current = new ForcedPass.Attempt(a.getId(), a.getUserId(), a.isPartRetry(), now);
        List<ForcedPass.Attempt> all = new ArrayList<>(stats.attemptsOf(a.getUserId(), a.getBankId(), a.getAssignmentId(), a.getId()).stream()
                .filter(h -> h.id() != a.getId()).toList());
        all.add(current);

        var state = state(rule, QuestionBank.EXAM.equals(modes.of(a)), a.getBankId(), bankGroups, all, current);
        int attemptNo = stats.submittedCount(a.getUserId(), a.getBankId(), a.getAssignmentId(), a.getId());
        Map<Long, Question> byQuestion = questions.stream().collect(Collectors.toMap(Question::getId, q -> q));
        List<HardQuestion> hard = hardQuestions(a, rule, all, bankGroups)
                .map(list -> list.stream().filter(w -> byQuestion.containsKey(w.questionId())).map(w -> {
                    Question q = byQuestion.get(w.questionId());
                    return new HardQuestion(q.getId(), q.getPrompt(), w.wrongCount(), Parts.hasScript(q, bankGroups.get(w.partId())));
                }).toList())
                .orElse(null);
        return new ForcedResult(correct, total, total == 0 ? 0 : Math.round(correct * 100f / total),
                rule.byPart() ? null : rule.passPctTotal(), state.passed(), state.parts(), a.isPartRetry(),
                attemptNo, rule.hintEveryN(), hard, state.byPart(), state.allDone(), state.overallCorrect(), state.overallTotal());
    }

    /** D-224: trạng thái nộp theo part của học viên trên bộ trước khi bắt đầu lượt, tính trên mọi lượt đã nộp. */
    @Transactional(readOnly = true)
    public ForcedPartsView partsOf(long userId, long bankId, Long assignmentId, RuleView rule, boolean examMode) {
        var all = stats.attemptsOf(userId, bankId, assignmentId, Long.MAX_VALUE);
        var s = state(rule, examMode, bankId, bankGroups(bankId), all, null);
        return new ForcedPartsView(s.byPart(), s.allDone(), s.passed(), s.overallCorrect(), s.overallTotal(),
                rule.byPart() ? null : rule.passPctTotal(), s.parts());
    }

    /** Tổng đúng/tổng câu theo lượt mới nhất của từng part khi đã đủ mọi part; rỗng nếu chưa đủ. Cho thưởng điểm cao (D-224). */
    @Transactional(readOnly = true)
    public Optional<int[]> overall(StudentAttempt a) {
        var snap = ForcedPass.snapshot(stats.attemptsOf(a.getUserId(), a.getBankId(), a.getAssignmentId(), a.getId()), stats.liveParts(a.getBankId()));
        return snap.allDone() ? Optional.of(new int[] {snap.correct(), snap.total()}) : Optional.empty();
    }

    private record State(boolean byPart, boolean allDone, Boolean passed, Integer overallCorrect, Integer overallTotal, List<PartResult> parts) {}

    private State state(RuleView rule, boolean examMode, long bankId, Map<Long, QuestionGroup> bankGroups, List<ForcedPass.Attempt> all,
                        ForcedPass.Attempt current) {
        Map<Long, Integer> live = stats.liveParts(bankId);
        List<QuestionGroup> tops = bankGroups.values().stream().filter(g -> g.getPartId() == null && live.containsKey(g.getId())).toList();
        boolean byPart = !examMode && tops.size() >= 2 && !live.containsKey(null) // chỉ nộp theo part khi mọi câu đều thuộc part
                && bankGroups.values().stream().noneMatch(QuestionGroup::hasVideo); // D-159: bộ video phải đạt mọi video trong MỘT lượt
        var snap = ForcedPass.snapshot(all, live);
        List<PartResult> parts = new ArrayList<>();
        for (QuestionGroup g : tops) {
            var latest = snap.latest().get(g.getId());
            int n = (int) all.stream().filter(x -> x.parts().containsKey(g.getId())).count();
            Integer pct = rule.byPart() ? rule.thresholdOf(g.getId()) : null;
            Boolean partPassed = pct == null ? null : ForcedPass.partPassedEver(g.getId(), pct, all);
            parts.add(new PartResult(g.getId(), g.getTitle(), latest == null ? null : latest.correct(),
                    latest == null ? live.get(g.getId()) : latest.total(), pct, partPassed,
                    current != null && current.parts().containsKey(g.getId()), latest != null, n));
        }
        boolean ever = ForcedPass.passedEver(rule, all, live);
        Boolean passed = ever ? Boolean.TRUE : snap.allDone() ? Boolean.FALSE : null;
        return new State(byPart, snap.allDone(), passed, snap.allDone() ? snap.correct() : null, snap.allDone() ? snap.total() : null, parts);
    }

    /**
     * D-210: mỗi part đếm lượt riêng. Part CÓ audio và có mặt ở lượt này, mà số lượt đã nộp có part ấy (tới lượt này) chia hết cho N, thì các
     * câu sai từ wrongThreshold lần của part đó vào danh sách, nhiều lần sai trước. Bài Đọc không bao giờ có danh sách (D-224). Không part
     * nào đến mốc thì rỗng (Optional).
     */
    Optional<List<WrongCount>> hardQuestions(StudentAttempt a, RuleView rule) {
        return hardQuestions(a, rule, stats.attemptsOf(a.getUserId(), a.getBankId(), a.getAssignmentId(), a.getId()), bankGroups(a.getBankId()));
    }

    private Optional<List<WrongCount>> hardQuestions(StudentAttempt a, RuleView rule, List<ForcedPass.Attempt> upToNow,
                                                     Map<Long, QuestionGroup> bankGroups) {
        var self = upToNow.stream().filter(x -> x.id() == a.getId()).findFirst();
        if (self.isEmpty()) {
            return Optional.empty();
        }
        Set<Long> audioParts = bankGroups.values().stream().filter(g -> g.getAudioAssetId() != null).map(Parts::effectiveId).collect(Collectors.toSet());
        Set<Long> reached = new HashSet<>();
        for (Long part : self.get().parts().keySet()) {
            long k = upToNow.stream().filter(x -> x.parts().containsKey(part)).count();
            if (part != null && audioParts.contains(part) && k % rule.hintEveryN() == 0) {
                reached.add(part);
            }
        }
        if (reached.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(stats.hardQuestions(a.getUserId(), a.getBankId(), a.getAssignmentId(), a.getId(), rule.wrongThreshold()).stream()
                .filter(w -> reached.contains(w.partId())).toList());
    }

    private Map<Long, QuestionGroup> bankGroups(long bankId) {
        return groups.findByBankIdOrderBySortOrderAscIdAsc(bankId).stream()
                .collect(Collectors.toMap(QuestionGroup::getId, g -> g, (x, y) -> x, LinkedHashMap::new));
    }

    private static Long partOf(Question q, Map<Long, QuestionGroup> bankGroups) {
        QuestionGroup g = q.getGroupId() == null ? null : bankGroups.get(q.getGroupId());
        return g == null ? null : Parts.effectiveId(g);
    }
}
