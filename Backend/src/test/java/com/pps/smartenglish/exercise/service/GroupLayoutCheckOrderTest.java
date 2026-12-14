package com.pps.smartenglish.exercise.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionGroup;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.repository.QuestionGroupRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.media.service.VideoMediaService;
import com.pps.smartenglish.shared.error.ApiException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Mốc Video phản xạ (D-158) không được phụ thuộc thứ tự hàng mà DB trả về khi các câu cùng thứ tự (CI chập chờn trước đây). */
class GroupLayoutCheckOrderTest {

    private static final long GROUP = 7L;

    private static Question reflex(long id, int at) {
        var q = new Question(1L, QuestionType.SPEAKING, "Câu", JsonNodeFactory.instance.objectNode().put("at", at).put("prompt", "Why?"), null, null, 0);
        q.setVariant("VIDEO_SHORT");
        q.setGroupId(GROUP);
        ReflectionTestUtils.setField(q, "id", id);
        return q;
    }

    private static GroupLayoutCheck check(List<Question> rows) {
        var g = new QuestionGroup(1L, 0, "Video", null, null);
        ReflectionTestUtils.setField(g, "id", GROUP);
        g.setVideoYoutubeId("dQw4w9WgXcQ");
        g.setVideoDurationSec(300);
        var groups = mock(QuestionGroupRepository.class);
        var questions = mock(QuestionRepository.class);
        when(groups.findById(GROUP)).thenReturn(Optional.of(g));
        when(questions.findByGroupIdAndArchivedAtIsNull(GROUP)).thenReturn(rows);
        return new GroupLayoutCheck(groups, questions, mock(VideoMediaService.class));
    }

    @Test
    void sameSortOrderFollowsCreationOrderWhateverTheRowOrder() {
        var payload = JsonNodeFactory.instance.objectNode().put("at", 30).put("prompt", "Which?");
        // DB trả câu tạo sau (id 12, mốc 20) trước câu tạo trước (id 11, mốc 10)
        assertDoesNotThrow(() -> check(List.of(reflex(12, 20), reflex(11, 10)))
                .checkQuestion(QuestionType.SPEAKING, "VIDEO_DISCUSS", payload, null, GROUP, null, null));
        // mốc thật sự lùi theo thứ tự tạo vẫn bị chặn
        assertThrows(ApiException.class, () -> check(List.of(reflex(12, 10), reflex(11, 20)))
                .checkQuestion(QuestionType.SPEAKING, "VIDEO_DISCUSS", payload, null, GROUP, null, null));
    }
}
