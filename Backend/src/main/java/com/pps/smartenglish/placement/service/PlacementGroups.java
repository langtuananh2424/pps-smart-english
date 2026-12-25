package com.pps.smartenglish.placement.service;

import com.pps.smartenglish.exercise.api.QuestionGroupReader;
import com.pps.smartenglish.exercise.api.QuestionGroupReader.Group;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.placement.dto.PlacementDtos.GroupOut;
import com.pps.smartenglish.shared.error.ApiException;
import java.time.Duration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Nhóm câu của đề đầu vào (D-39 phần Nghe, D-133 bài đọc chung): link audio và ảnh sống hết lượt làm. */
@Component
class PlacementGroups {

    /** Bù lệch đồng hồ và lần nghe bắt đầu sát giờ nộp. */
    private static final Duration LINK_SLACK = Duration.ofMinutes(5);

    private final QuestionGroupReader groups;

    PlacementGroups(QuestionGroupReader groups) {
        this.groups = groups;
    }

    /** Mọi link ký của đề (audio, ảnh) phải sống hết lượt: Part sau có thể mở sau hàng chục phút. */
    static Duration linkTtl(long remainingSec) {
        return Duration.ofSeconds(remainingSec).plus(LINK_SLACK);
    }

    List<GroupOut> of(long bankId, long remainingSec) {
        return groups.ofBank(bankId, linkTtl(remainingSec)).stream()
                .map(g -> new GroupOut(g.id(), g.title(), g.instruction(), g.passageHtml(), g.sortOrder(), g.audioUrl() != null,
                        g.audioDurationMs(), g.audioUrl(), g.partId(), g.layout())).toList();
    }

    /** Lúc xuất bản: màn đầu vào không phát video, ô trống nào cũng phải có câu, và mỗi Part (nhóm gốc cùng nhóm con) chỉ thuộc một kỹ năng (D-261). */
    void requirePlayable(long bankId, List<Question> questions) {
        var video = groups.withVideo(bankId);
        if (!video.isEmpty()) {
            throw ApiException.invalid("groups", "placement_group_unsupported", String.join(", ", video));
        }
        var unbound = groups.unboundSlots(bankId);
        if (!unbound.isEmpty()) {
            throw ApiException.invalid("groups", "placement_slots_unbound", String.join("; ", unbound));
        }
        var byId = groups.ofBank(bankId, LINK_SLACK).stream().collect(Collectors.toMap(Group::id, g -> g));
        Map<Long, Set<String>> skills = new LinkedHashMap<>();
        for (Question q : questions) {
            var g = q.getArchivedAt() == null && q.getGroupId() != null ? byId.get(q.getGroupId()) : null;
            if (g != null) {
                skills.computeIfAbsent(g.partId() == null ? g.id() : g.partId(), k -> new HashSet<>()).add(q.getSkill());
            }
        }
        var mixed = skills.entrySet().stream().filter(e -> e.getValue().size() > 1).map(e -> byId.get(e.getKey()))
                .map(g -> g.title() == null ? "#" + g.id() : g.title()).toList();
        if (!mixed.isEmpty()) {
            throw ApiException.invalid("groups", "placement_part_mixed_skills", String.join(", ", mixed));
        }
    }
}
