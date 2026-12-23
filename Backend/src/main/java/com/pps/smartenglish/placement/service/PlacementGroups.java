package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.api.QuestionGroupReader;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.util.List;
import org.springframework.stereotype.Component;

/** Nhóm câu của đề đầu vào (D-39 phần Nghe, D-133 bài đọc chung): link audio sống hết lượt làm. */
@Component
class PlacementGroups {

    /** Bù lệch đồng hồ và lần nghe bắt đầu sát giờ nộp. */
    private static final Duration AUDIO_SLACK = Duration.ofMinutes(5);

    private final QuestionGroupReader groups;

    PlacementGroups(QuestionGroupReader groups) {
        this.groups = groups;
    }

    List<GroupOut> of(long bankId, long remainingSec) {
        return groups.ofBank(bankId, Duration.ofSeconds(remainingSec).plus(AUDIO_SLACK)).stream()
                .map(g -> new GroupOut(g.id(), g.title(), g.instruction(), g.passageHtml(), g.sortOrder(), g.audioUrl() != null,
                        g.audioDurationMs(), g.audioUrl(), g.partId())).toList();
    }

    /** Màn làm bài đầu vào chưa vẽ được video và bố cục nhóm (bảng, sơ đồ...): chặn lúc xuất bản thay vì để câu mất đề. */
    void requirePlayable(long bankId) {
        var bad = groups.withVideoOrLayout(bankId);
        if (!bad.isEmpty()) {
            throw ApiException.invalid("groups", "placement_group_unsupported", String.join(", ", bad));
        }
    }
}
