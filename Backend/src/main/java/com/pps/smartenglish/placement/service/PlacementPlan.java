package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.dto.QuestionBankSkillCount;
import com.pps.smartenglish.placement.domain.PlacementLink;
import com.pps.smartenglish.placement.dto.PlacementLiveDtos.StepPreview;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Các phần của một đề theo thứ tự của ca, kèm số câu và thời gian; dùng cho xem trước và chụp lúc bắt đầu lượt. */
@Component
class PlacementPlan {

    private final Map<String, Integer> defaultMinutes;
    private final int defaultListens;

    PlacementPlan(@Value("${app.placement.skill-minutes.listening:30}") int listening,
                  @Value("${app.placement.skill-minutes.reading:60}") int reading,
                  @Value("${app.placement.skill-minutes.grammar:30}") int grammar,
                  @Value("${app.placement.skill-minutes.writing:60}") int writing,
                  @Value("${app.placement.listen-limit:1}") int defaultListens) {
        this.defaultListens = defaultListens;
        this.defaultMinutes = Map.of(PlacementParts.LISTENING, listening, PlacementParts.READING, reading,
                PlacementParts.GRAMMAR, grammar, PlacementParts.WRITING, writing);
    }

    /** Chỉ phần đề có câu. */
    List<StepPreview> of(QuestionBank bank, PlacementLink link, List<QuestionBankSkillCount> counts) {
        var bySkill = counts.stream().filter(c -> c.skill() != null && c.count() > 0)
                .collect(Collectors.toMap(QuestionBankSkillCount::skill, QuestionBankSkillCount::count));
        var chosen = link.getSkills() == null ? PlacementParts.ALL : List.of(link.getSkills().split(","));
        return PlacementParts.ordered(link.getSkillOrder()).stream()
                .filter(skill -> bySkill.containsKey(skill) && chosen.contains(skill))
                .map(skill -> new StepPreview(skill, bySkill.get(skill), seconds(bank, skill))).toList();
    }

    /** Số lần nghe mỗi đoạn của ca; 0 = không giới hạn. */
    int listenLimit(PlacementLink link) {
        return link.getListenLimit() != null ? link.getListenLimit() : defaultListens;
    }

    /** Null = không tính giờ (Nói). */
    private Integer seconds(QuestionBank bank, String skill) {
        if (PlacementParts.SPEAKING.equals(skill)) {
            return null;
        }
        Integer own = PlacementParts.WRITING.equals(skill) ? bank.getWritingTimeLimitSec()
                : bank.getSkillTimeLimits() == null ? null : bank.getSkillTimeLimits().get(skill);
        return own != null ? own : defaultMinutes.get(skill) * 60;
    }
}
