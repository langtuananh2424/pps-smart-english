package com.pps.smartenglish.lms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pps.smartenglish.catalog.dto.VocabDtos.Answer;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import com.pps.smartenglish.catalog.dto.VocabDtos.Word;
import com.pps.smartenglish.lms.repository.VocabSessionRepository.Row;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Câu và câu trả lời của một phiên, đọc từ JSON đã lưu. */
final class VocabSessionState {

    /** correctCards: các từ trả lời đúng của câu. answer null khi bỏ qua. */
    record Answered(Answer answer, boolean skipped, Set<Long> correctCards) {}

    final List<Question> questions;
    final Map<Integer, Answered> answers;

    private VocabSessionState(List<Question> questions, Map<Integer, Answered> answers) {
        this.questions = questions;
        this.answers = answers;
    }

    static VocabSessionState read(Row row, ObjectMapper json) {
        try {
            return new VocabSessionState(new ArrayList<>(json.readValue(row.questions(), new TypeReference<List<Question>>() {})),
                    new LinkedHashMap<>(json.readValue(row.answers(), new TypeReference<Map<Integer, Answered>>() {})));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    static String write(Object value, ObjectMapper json) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    Optional<Question> question(Integer id) {
        return questions.stream().filter(q -> id != null && q.id() == id).findFirst();
    }

    List<Question> retriesOf(int questionId) {
        return questions.stream().filter(q -> q.retryOf() != null && q.retryOf() == questionId).toList();
    }

    boolean finished() {
        return answers.size() == questions.size();
    }

    /** Kết quả chỉ tính lần hỏi đầu và bỏ câu đã bỏ qua. */
    List<Word> words(boolean correct) {
        List<Word> out = new ArrayList<>();
        for (var q : questions) {
            var a = answers.get(q.id());
            if (q.retryOf() == null && a != null && !a.skipped()) {
                q.words().stream().filter(w -> a.correctCards().contains(w.cardId()) == correct).forEach(out::add);
            }
        }
        return out;
    }
}
