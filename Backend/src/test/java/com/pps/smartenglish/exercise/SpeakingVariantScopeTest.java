package com.pps.smartenglish.exercise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pps.smartenglish.ai.AiTestSupport;
import com.pps.smartenglish.classroom.repository.AssignableRepository;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import com.pps.smartenglish.exercise.repository.AttemptPassRepository;
import com.pps.smartenglish.exercise.repository.ExtraPoolRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * D-202: sau khi gộp 5 kiểu nói vào SPEAKING, câu có biến thể (AFTER_AUDIO, VIDEO_*) vẫn bị loại khỏi Luyện thêm và giao riêng như kiểu cũ,
 * và chỉ biến thể VIDEO_* làm bộ cần lượt đạt (AFTER_AUDIO trước đây không nằm trong danh sách Video phản xạ).
 */
class SpeakingVariantScopeTest extends AiTestSupport {

    @Autowired ExtraPoolRepository pool;
    @Autowired AssignableRepository assignable;
    @Autowired AttemptPassRepository passRows;

    private long course;
    private long topic;

    private long bankOf(String mode) {
        return insert("question_banks", Map.of("topic_id", topic, "title", "Bộ " + UUID.randomUUID().toString().substring(0, 4),
                "is_trial", false, "status", "PUBLISHED", "mode", mode));
    }

    private void newCourse() {
        course = insert("courses", Map.of("slug", "spk-" + UUID.randomUUID(), "title", "Khóa", "status", "PUBLISHED"));
        long level = insert("course_levels", Map.of("course_id", course, "code", "A", "title", "Level A", "status", "PUBLISHED"));
        topic = insert("topics", Map.of("level_id", level, "title", "Topic", "status", "PUBLISHED"));
    }

    private long speaking(long bank, String variant, int order) {
        return speakingQuestion(bank, variant, order, "Câu nói", "{\"prompt\":\"Say it.\"}", "{}");
    }

    @Test
    void extraPoolAndAssignableTakeOnlyFreeSpeaking() throws Exception {
        newCourse();
        long bank = bankOf("PRACTICE");
        long free = question(bank, "SPEAKING", 1, "Tự do", "{\"part\":1,\"prompt\":\"Say it.\"}", "{}");
        List<Long> restricted = new ArrayList<>();
        int order = 2;
        restricted.add(speaking(bank, SpeakingVariant.AFTER_AUDIO.name(), order++));
        for (SpeakingVariant v : SpeakingVariant.values()) {
            if (v.video()) {
                restricted.add(speaking(bank, v.name(), order++)); // không gắn nhóm: chỉ biến thể mới chặn được
            }
        }
        var student = student(5);

        var candidates = pool.candidates(student.id(), course, List.of(topic), List.of("SPEAKING"), 50).stream()
                .map(ExtraPoolRepository.Candidate::questionId).collect(Collectors.toSet());
        assertEquals(Set.of(free), candidates);
        assertEquals(1, pool.counts(student.id(), course, List.of("SPEAKING")).stream().mapToInt(ExtraPoolRepository.CountRow::n).sum());

        var assignableIds = assignable.aiQuestions(course).stream().map(r -> ((Number) r[0]).longValue()).collect(Collectors.toSet());
        assertTrue(assignableIds.contains(free));
        restricted.forEach(id -> assertFalse(assignableIds.contains(id), "câu nói biến thể không được giao riêng: " + id));
    }

    @Test
    void onlyVideoVariantsMakeABankTracked() throws Exception {
        newCourse();
        long plain = bankOf("PRACTICE");
        question(plain, "SPEAKING", 1, "Tự do", "{\"part\":1,\"prompt\":\"Say it.\"}", "{}");
        long afterAudio = bankOf("PRACTICE");
        speaking(afterAudio, "AFTER_AUDIO", 1);
        long video = bankOf("PRACTICE");
        speaking(video, "VIDEO_PICTURE", 1);
        long archived = bankOf("PRACTICE");
        long gone = speaking(archived, "VIDEO_SHORT", 1);
        jdbc.update("update questions set archived_at = CURRENT_TIMESTAMP where id = ?", gone);

        var tracked = passRows.trackedBankIds(List.of(plain, afterAudio, video, archived), SpeakingVariant.videoNames());
        assertEquals(List.of(video), tracked);
    }
}
