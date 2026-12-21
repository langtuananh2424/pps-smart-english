package com.pps.smartenglish.exercise.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.dto.BankPackage;
import com.pps.smartenglish.exercise.dto.BankPackage.QuestionItem;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Chọn PayloadPreparer theo dạng (cùng kiểu QuestionValidators); dạng không có preparer giữ nguyên payload. */
@Component
public class PayloadPreparers {

    private final Map<QuestionType, PayloadPreparer> preparers = new EnumMap<>(QuestionType.class);

    PayloadPreparers(List<PayloadPreparer> all) {
        all.forEach(p -> preparers.put(p.type(), p));
    }

    public JsonNode prepare(QuestionType type, JsonNode payload) {
        var preparer = preparers.get(type);
        return preparer == null || payload == null ? payload : preparer.prepare(payload);
    }

    /**
     * Điền sẵn cho cả gói nhập trước khi kiểm từng câu, mỗi dạng một lượt (D-240: 500 câu Đọc to từ đọc từ điển phát âm một lần). Câu có dạng lạ
     * hoặc payload rỗng giữ nguyên để bộ kiểm báo lỗi đúng dòng.
     */
    public BankPackage prepareAll(BankPackage pkg) {
        List<QuestionItem> items = new ArrayList<>(pkg.questionList());
        preparers.forEach((type, preparer) -> {
            List<Integer> at = new ArrayList<>();
            List<JsonNode> payloads = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                QuestionItem q = items.get(i);
                JsonNode payload = q == null ? null : QuestionValidators.normalize(q.payload()); // mục null: bộ kiểm báo import_json
                if (payload != null && type.name().equals(q.type())) {
                    at.add(i);
                    payloads.add(payload);
                }
            }
            if (at.isEmpty()) {
                return;
            }
            List<JsonNode> prepared = preparer.prepareAll(payloads);
            for (int j = 0; j < at.size(); j++) {
                items.set(at.get(j), withPayload(items.get(at.get(j)), prepared.get(j)));
            }
        });
        return new BankPackage(pkg.format(), pkg.parts(), pkg.groups(), items);
    }

    private static QuestionItem withPayload(QuestionItem q, JsonNode payload) {
        return new QuestionItem(q.key(), q.group(), q.type(), q.variant(), q.sortOrder(), q.prompt(), q.promptHtml(), q.choices(), payload,
                q.answerKey(), q.explanation(), q.tags(), q.topicTags(), q.skill(), q.instruction(), q.transcriptExcerpt(), q.media(), q.origin());
    }
}
