package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.AttemptPassRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * D-177: lượt đạt của nhiều lượt đã nộp cùng lúc, đúng luật của ResultAssembler (D-159, D-145): bộ có Video từ nối thì đạt khi mọi
 * nhóm video đạt, bộ khác đạt khi điểm đạt ngưỡng của bộ. Bài giao của bộ có Video từ nối hoặc Video phản xạ chỉ xong khi có lượt đạt.
 */
@Service
public class AttemptPass {

    private static final List<String> TRACKED = Arrays.stream(QuestionType.values())
            .filter(t -> t == QuestionType.VIDEO_CONNECTIVE || t.isVideoReflex()).map(Enum::name).toList();

    private final AttemptPassRepository rows;
    private final QuestionBankRepository banks;

    AttemptPass(AttemptPassRepository rows, QuestionBankRepository banks) {
        this.rows = rows;
        this.banks = banks;
    }

    /** Trong bankIds, những bộ cần lượt đạt. */
    @Transactional(readOnly = true)
    public Set<Long> trackedBanks(Collection<Long> bankIds) {
        return bankIds.isEmpty() ? Set.of() : Set.copyOf(rows.bankIdsWithTypes(bankIds, TRACKED));
    }

    /**
     * Theo id lượt đã nộp: true đạt, false chưa đạt. Không có trong map: lượt chưa nộp hoặc còn câu AI chưa chốt điểm (chưa biết).
     * Bộ không có ngưỡng đạt (đề đầu vào, Luyện thêm) coi là đạt.
     */
    @Transactional(readOnly = true)
    public Map<Long, Boolean> passed(Collection<Long> attemptIds) {
        if (attemptIds.isEmpty()) {
            return Map.of();
        }
        var data = rows.passInputs(attemptIds, names(ResultAssembler.AI_SESSION_TYPES), names(ResultAssembler.REWRITE_TYPES));
        Map<Long, Integer> passPct = passPcts(data.stream().map(r -> ((Number) r[1]).longValue()).collect(Collectors.toSet()));
        Map<Long, Boolean> out = new HashMap<>();
        for (Object[] r : data) {
            boolean awaiting = (Boolean) r[6];
            if (awaiting) {
                continue;
            }
            Integer pct = passPct.get(((Number) r[1]).longValue());
            boolean ok = (Boolean) r[4] ? (Boolean) r[5]
                    : pct == null || Boolean.TRUE.equals(ResultAssembler.passed(pct, (BigDecimal) r[2], ((Number) r[3]).intValue(), false));
            out.put(((Number) r[0]).longValue(), ok);
        }
        return out;
    }

    /** Trong attemptIds, những lượt đã biết là chưa đạt (lượt chưa chốt điểm không nằm trong đây). */
    @Transactional(readOnly = true)
    public Set<Long> notPassed(Collection<Long> attemptIds) {
        return passed(attemptIds).entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    /** Ngưỡng đạt của bộ thường; đề đầu vào và Luyện thêm không có (giống ResultAssembler). */
    private Map<Long, Integer> passPcts(Set<Long> bankIds) {
        Map<Long, Integer> out = new HashMap<>();
        for (QuestionBank b : banks.findAllById(bankIds)) {
            if (!b.isPlacement() && !b.isExtra()) {
                out.put(b.getId(), b.getPassPct());
            }
        }
        return out;
    }

    private static List<String> names(Set<QuestionType> types) {
        return types.stream().map(Enum::name).toList();
    }
}
