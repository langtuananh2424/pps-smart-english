package com.pps.smartenglish.exercise.listening;

import com.pps.smartenglish.exercise.domain.Question;
import com.pps.smartenglish.exercise.domain.QuestionGroup;

/** D-182: Phần hiệu lực của nhóm = coalesce(part_id, id); lượt nghe, ngưỡng và kết quả theo Phần đều tính theo id này. */
final class Parts {

    private Parts() {}

    static long effectiveId(QuestionGroup g) {
        return g.getPartId() != null ? g.getPartId() : g.getId();
    }

    /** D-210: câu có script riêng hoặc Phần (nhóm cấp trên, null nếu câu không nhóm) có script; khớp điều kiện của ScriptService. */
    static boolean hasScript(Question q, QuestionGroup part) {
        return q.getTranscriptExcerpt() != null && !q.getTranscriptExcerpt().isBlank() || part != null && part.getTranscriptHtml() != null;
    }
}
