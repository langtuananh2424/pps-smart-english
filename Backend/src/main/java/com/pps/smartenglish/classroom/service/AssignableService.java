package com.pps.smartenglish.classroom.service;

import com.pps.smartenglish.classroom.dto.AssignmentDtos.AssignableBank;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.AssignableQuestion;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.AssignableTopic;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.AssignableTree;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.ForcedPartView;
import com.pps.smartenglish.classroom.dto.AssignmentDtos.ForcedRuleView;
import com.pps.smartenglish.classroom.repository.AssignableRepository;
import com.pps.smartenglish.exercise.listening.ForcedRules;
import com.pps.smartenglish.exercise.listening.ListeningProperties;
import com.pps.smartenglish.shared.error.ApiException;
import org.springframework.http.HttpStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** FR-ASG-01: cây nội dung giao được của khóa của lớp, 3 truy vấn cố định. Chỉ nhân sự của lớp (NFR-SEC-05). */
@Service
public class AssignableService {

    static final int TITLE_MAX = 120;

    private final ClassAccess access;
    private final AssignableRepository repo;
    private final ForcedRules forcedRules;
    private final ListeningProperties props;

    AssignableService(ClassAccess access, AssignableRepository repo, ForcedRules forcedRules, ListeningProperties props) {
        this.props = props;
        this.access = access;
        this.repo = repo;
        this.forcedRules = forcedRules;
    }

    /** Luật Luyện ép của bộ cho form giao bài. Bộ ngoài tập giao được của khóa lớp: 404 (không lộ bộ khóa khác); bộ không LOCKED: 409. */
    @Transactional(readOnly = true)
    public ForcedRuleView forcedRule(long callerId, long classId, long bankId) {
        long courseId = access.requireStaff(callerId, classId).getCourseId();
        Object[] row = repo.banks(courseId).stream().filter(r -> ((Number) r[0]).longValue() == bankId).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "bank_not_found", "Không tìm thấy bộ câu hỏi"));
        if (!Boolean.TRUE.equals(row[5])) {
            throw new ApiException(HttpStatus.CONFLICT, "forced_listening_off", "Bộ câu hỏi chưa bật chế độ Luyện ép");
        }
        var rule = forcedRules.forBank(bankId);
        var parts = repo.forcedParts(bankId).stream().map(r -> {
            long id = ((Number) r[0]).longValue();
            return new ForcedPartView(id, (String) r[1], ((Number) r[2]).intValue(), rule.thresholdOf(id));
        }).toList();
        return new ForcedRuleView(rule.thresholdMode(), rule.passPctTotal(), parts, rule.playLimit(), rule.hintEveryN(), rule.wrongThreshold(),
                props.maxPlayLimit(), props.maxHintEveryN(), props.maxWrongThreshold(), repo.hasAudio(bankId));
    }

    @Transactional(readOnly = true)
    public AssignableTree tree(long callerId, long classId) {
        long courseId = access.requireStaff(callerId, classId).getCourseId();
        Map<Long, List<AssignableBank>> banks = new LinkedHashMap<>();
        for (Object[] r : repo.banks(courseId)) {
            banks.computeIfAbsent(((Number) r[1]).longValue(), k -> new ArrayList<>())
                    .add(new AssignableBank(((Number) r[0]).longValue(), (String) r[2], (String) r[3], ((Number) r[4]).intValue(), Boolean.TRUE.equals(r[5])));
        }
        Map<Long, List<AssignableQuestion>> ai = new LinkedHashMap<>();
        for (Object[] r : repo.aiQuestions(courseId)) {
            String p = (String) r[3];
            ai.computeIfAbsent(((Number) r[1]).longValue(), k -> new ArrayList<>())
                    .add(new AssignableQuestion(((Number) r[0]).longValue(), (String) r[2], p.length() > TITLE_MAX ? p.substring(0, TITLE_MAX) : p));
        }
        List<AssignableTopic> topics = new ArrayList<>();
        for (Object[] r : repo.topics(courseId)) {
            long id = ((Number) r[0]).longValue();
            topics.add(new AssignableTopic(id, (String) r[1], topics.size(), banks.getOrDefault(id, List.of()), ai.getOrDefault(id, List.of())));
        }
        return new AssignableTree(courseId, topics);
    }
}
