package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.config.ExamBandProperties;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.StudentAnswer;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.dto.ExamBandDtos.AttemptBands;
import com.pps.smartenglish.exercise.dto.ExamBandDtos.SkillBand;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.repository.ExamBandRuleRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAnswerRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import com.pps.smartenglish.placement.service.Bands;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * FR-EXAM-03, D-12: band của lượt thi khóa, tính lúc đọc từ credit đã lưu và bảng quy đổi hiện hành của đề, nên chấm lại
 * hay chấm xong thì band tự đúng. D-199, D-203: đề thi ngoài đầu vào dùng bảng Viết mặc định khi chưa có bảng Viết riêng.
 */
@Component
public class ExamBands {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final String WRITING = QuestionType.WRITING.name();

    /** Band tổng của lượt đã nộp gần nhất (D-63). */
    public record Latest(BigDecimal overall, Instant at) {}

    private final ExamBandRuleRepository rules;
    private final QuestionBankRepository banks;
    private final QuestionRepository questions;
    private final StudentAnswerRepository answers;
    private final StudentAttemptRepository attempts;
    private final GraderRegistry graders;
    private final NavigableMap<Integer, BigDecimal> writingDefault;

    ExamBands(ExamBandRuleRepository rules, QuestionBankRepository banks, QuestionRepository questions,
              StudentAnswerRepository answers, StudentAttemptRepository attempts, GraderRegistry graders,
              ExamBandProperties properties) {
        this.graders = graders;
        this.rules = rules;
        this.banks = banks;
        this.questions = questions;
        this.answers = answers;
        this.attempts = attempts;
        this.writingDefault = properties.writingTable();
    }

    /**
     * Lượt phải đã nộp. Mỗi kỹ năng có % điểm; band cần bảng riêng hoặc bảng mặc định và hết câu đang chấm.
     */
    AttemptBands of(StudentAttempt attempt) {
        long bankId = attempt.getBankId();
        Map<String, NavigableMap<Integer, BigDecimal>> tables = new HashMap<>();
        for (var rule : rules.findByBankIdOrderBySkillAscMinPercentAsc(bankId)) {
            tables.computeIfAbsent(rule.getSkill(), skill -> new TreeMap<>()).put(rule.getMinPercent(), rule.getBand());
        }
        boolean defaultOnly = tables.isEmpty();
        if (defaultOnly && (!allowsWritingDefault(bankId) || questions.countByBankIdAndType(bankId, WRITING) == 0)) {
            return null;
        }
        var activeQuestions = questions.findActiveByBankId(bankId);
        if (!tables.containsKey(WRITING) && activeQuestions.stream().anyMatch(q -> q.getType() == QuestionType.WRITING)
                && (defaultOnly || allowsWritingDefault(bankId))) {
            tables.put(WRITING, writingDefault);
        }
        if (tables.isEmpty()) {
            return null;
        }
        Map<Long, StudentAnswer> byQuestion = new LinkedHashMap<>();
        answers.findByAttemptId(attempt.getId()).forEach(a -> byQuestion.put(a.getQuestionId(), a));
        Map<String, BigDecimal> earned = new LinkedHashMap<>();
        Map<String, Integer> total = new LinkedHashMap<>();
        Set<String> pendingSkills = new HashSet<>();
        for (Question q : activeQuestions) {
            String skill = skillOf(q);
            if (skill == null) {
                continue;
            }
            var a = byQuestion.get(q.getId());
            if (a != null && awaiting(q, a)) {
                pendingSkills.add(skill);
            }
            earned.merge(skill, a == null || a.getCredit() == null ? BigDecimal.ZERO : a.getCredit(), BigDecimal::add);
            total.merge(skill, 1, Integer::sum);
        }
        if (total.isEmpty()) {
            return null;
        }
        Map<String, SkillBand> skills = new LinkedHashMap<>();
        total.forEach((skill, n) -> {
            BigDecimal correct = earned.get(skill).setScale(2, RoundingMode.HALF_UP);
            // tính từ điểm chưa làm tròn; DOWN để 69,996 không làm tròn thành 70 rồi lọt mốc
            BigDecimal percent = earned.get(skill).multiply(HUNDRED).divide(BigDecimal.valueOf(n), 2, RoundingMode.DOWN);
            var table = tables.get(skill);
            BigDecimal band = table == null || pendingSkills.contains(skill) ? null : bandFor(table, percent);
            skills.put(skill, new SkillBand(correct, n, percent, band));
        });
        var bandValues = skills.values().stream().map(SkillBand::band).filter(Objects::nonNull).toList();
        boolean bandedPending = pendingSkills.stream().anyMatch(tables::containsKey);
        BigDecimal overall = bandValues.isEmpty() || bandedPending ? null : Bands.overall(bandValues);
        return new AttemptBands(skills, overall, !pendingSkills.isEmpty());
    }

    private boolean allowsWritingDefault(long bankId) {
        return banks.findById(bankId).filter(bank -> QuestionBank.EXAM.equals(bank.getMode()) && !bank.isPlacement()).isPresent();
    }

    /** D-167: Viết là WRITING, Nói (gồm nghe ghi âm, video phản xạ) là SPEAKING; câu tự chấm theo skill người soạn chọn. */
    private String skillOf(Question q) {
        if (q.getType() == QuestionType.WRITING) {
            return WRITING;
        }
        if (q.getType().isSpeakingLike()) {
            return "SPEAKING";
        }
        return graders.isAutoGraded(q.getType()) ? q.getSkill() : null;
    }

    /** Viết/Nói chờ credit từ phiên AI; câu tự chấm chờ is_correct (viết lại do AI chấm). */
    private static boolean awaiting(Question q, StudentAnswer a) {
        return ResultAssembler.AI_SESSION_TYPES.contains(q.getType()) ? a.getCredit() == null : a.getCorrect() == null;
    }

    /** Band của lượt đã nộp gần nhất (đầy đủ kết quả) có bảng quy đổi riêng hoặc bảng Viết mặc định. */
    public Optional<Latest> latest(long userId) {
        return attempts.findLatestBanded(userId, Pageable.ofSize(1)).stream().findFirst()
                .flatMap(a -> Optional.ofNullable(of(a)).filter(x -> x.overall() != null).map(b -> new Latest(b.overall(), a.getSubmittedAt())));
    }

    static BigDecimal bandFor(NavigableMap<Integer, BigDecimal> table, BigDecimal percent) {
        var matched = table.floorEntry(percent.setScale(0, RoundingMode.FLOOR).intValueExact());
        return (matched == null ? BigDecimal.ZERO : matched.getValue()).setScale(1, RoundingMode.HALF_UP);
    }
}
