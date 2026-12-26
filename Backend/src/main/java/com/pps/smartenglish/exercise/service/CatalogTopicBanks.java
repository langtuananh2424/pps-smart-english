package com.pps.smartenglish.exercise.service;

import com.pps.smartenglish.catalog.port.TopicBanks;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionUsage;
import java.sql.Types;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class CatalogTopicBanks implements TopicBanks {

    // entity không ghi section_id, sort_order nên ghi hàng loạt bằng SQL
    private static final String PLACE =
            "update question_banks set section_id = ?, sort_order = ?, updated_at = current_timestamp where id = ? and topic_id = ?";
    private static final int[] PLACE_TYPES = {Types.BIGINT, Types.INTEGER, Types.BIGINT, Types.BIGINT};

    private final QuestionBankRepository banks;
    private final NamedParameterJdbcTemplate jdbc;

    private final CmsBankAccess access;

    CatalogTopicBanks(QuestionBankRepository banks, NamedParameterJdbcTemplate jdbc, CmsBankAccess access) {
        this.access = access;
        this.banks = banks;
        this.jdbc = jdbc;
    }

    @Override
    public List<TopicBank> courseBanks(Collection<Long> topicIds) {
        var rows = banks.findByTopicIdInAndPurposeOrderByIdAsc(topicIds, QuestionBank.COURSE);
        var visible = java.util.Set.copyOf(access.visibleIds(rows.stream().map(QuestionBank::getId).toList()));
        return rows.stream().filter(b -> visible.contains(b.getId()))
                .map(b -> new TopicBank(b.getId(), b.getTopicId(), b.getLessonId(), b.getSectionId(), b.getSortOrder(),
                        b.getTitle(), b.getStatus(), b.getMode(), QuestionBank.PRACTICE.equals(b.getMode()))).toList();
    }

    @Override
    public boolean isTopicExam(long topicId, long bankId) {
        banks.lockById(bankId);
        return banks.findById(bankId).filter(b -> Long.valueOf(topicId).equals(b.getTopicId())
                && QuestionBank.EXAM.equals(b.getMode()) && QuestionBank.COURSE.equals(b.getPurpose())).isPresent();
    }

    @Override
    public boolean isCourseExam(long courseId, long bankId) {
        banks.lockById(bankId);
        return banks.findById(bankId).filter(b -> QuestionBank.EXAM.equals(b.getMode())).isPresent()
                && banks.findCourseId(bankId).filter(c -> c == courseId).isPresent();
    }

    @Override
    public void place(long topicId, List<Placement> placements) {
        jdbc.getJdbcTemplate().batchUpdate(PLACE, placements.stream()
                .map(p -> new Object[] {p.sectionId(), p.sortOrder(), p.bankId(), topicId}).toList(), PLACE_TYPES);
    }

    @Override
    public long countUsedQuestions(Collection<Long> bankIds) {
        Long n = jdbc.queryForObject("select count(*) from questions q where q.bank_id in (:banks) and " + QuestionUsage.USED,
                Map.of("banks", bankIds), Long.class);
        return n == null ? 0 : n;
    }
}
