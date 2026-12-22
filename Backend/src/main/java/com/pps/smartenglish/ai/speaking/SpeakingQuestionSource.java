package com.pps.smartenglish.ai.speaking;

import java.util.List;

/**
 * ai cần câu SPEAKING của exercise nhưng không phụ thuộc ngược vào exercise: exercise cài đặt interface này,
 * kiểm quyền vào bộ câu hỏi bằng đúng cơ chế bank hiện có.
 */
public interface SpeakingQuestionSource {

    /** Không tồn tại thì 404, không phải SPEAKING thì 400, không có quyền vào bộ câu hỏi thì 403. */
    default SpeakingQuestion find(long questionId, long userId) {
        return find(questionId, userId, false);
    }

    /** inAssignment: người gọi đã kiểm là người nhận bài giao đúng câu này, nên bỏ khóa unit tuần tự cho riêng câu đó (FR-ASG-01). */
    default SpeakingQuestion find(long questionId, long userId, boolean inAssignment) {
        return find(questionId, userId, inAssignment, null);
    }

    /** attemptId (khác null = inAttempt; cũng cho biết khóa trừ lượt của câu đề luyện tập, D-187): bản nộp nằm trong lượt làm bài đã được kiểm (AttemptLinks), nên câu của bộ thi khóa cũng nói được (D-82, D-145). */
    SpeakingQuestion find(long questionId, long userId, boolean inAssignment, Long attemptId);

    /** Mở phiên MỚI: như find nhưng câu đã lưu trữ (D-138) bị 400 question_archived; câu đề luyện tập không có lượt bị 409 practice_set_attempt_required. */
    SpeakingQuestion findForNewSession(long questionId, long userId, boolean inAssignment, Long attemptId);

    /**
     * maxSeconds đã áp mặc định theo part (D-43). cueCard rỗng nếu không phải part 2. Video phản xạ (D-158): maxRecordings > 0 là
     * số lần ghi tối đa mỗi câu mỗi lượt (0 = không giới hạn); writingFirst = phải qua bước Viết trước (VIDEO_SHORT).
     * reflexType: tên QuestionType của câu Video phản xạ (D-177, chọn cách chấm), null với câu Nói thường.
     */
    record SpeakingQuestion(long id, int part, String prompt, List<String> cueCard, int maxSeconds, String courseTitle, Long courseId,
                            int maxRecordings, boolean writingFirst, String reflexType) {

        /** reflexType của câu thuộc bộ luyện phản xạ nói (D-183): chấm engine, không trừ lượt từng câu, không đi nhánh Video phản xạ. */
        public static final String REFLEX_SET = "SPEAKING_REFLEX";
        /** reflexType của câu Clip phản xạ (D-248): bước nói chấm như bộ phản xạ nói (engine từng câu, Cam cả clip một lần khi nộp lượt). */
        public static final String REFLEX_CLIP = "REFLEX_CLIP";

        /** Câu chấm theo bộ: engine từng câu không trừ lượt, Cam chấm cả bộ khi nộp lượt (bộ phản xạ nói và Clip phản xạ). */
        public boolean isReflexSet() {
            return isBatchGraded(reflexType);
        }

        public boolean isReflexClip() {
            return REFLEX_CLIP.equals(reflexType);
        }

        public static boolean isBatchGraded(String reflexType) {
            return REFLEX_SET.equals(reflexType) || REFLEX_CLIP.equals(reflexType);
        }
    }
}
