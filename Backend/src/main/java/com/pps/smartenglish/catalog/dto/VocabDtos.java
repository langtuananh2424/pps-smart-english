package com.pps.smartenglish.catalog.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/** FR-LMS-08: câu luyện tự sinh từ thẻ. Question được chụp nguyên vào phiên (jsonb) nên đổi tên trường phải giữ đọc được phiên cũ. */
public final class VocabDtos {

    private VocabDtos() {}

    /** level: bậc khó, từ đúng nhiều lần thì gặp bậc cao hơn. */
    public enum Kind {
        MEANING_CHOICE(1), IMAGE_CHOICE(1), MATCH(1), LISTEN_CHOICE(2), SPELL(2), GAP(3);

        private final int level;

        Kind(int level) {
            this.level = level;
        }

        /** Câu cần tải audio hoặc ảnh: tải không được thì cho bỏ qua. */
        public boolean media() {
            return this == LISTEN_CHOICE || this == IMAGE_CHOICE;
        }

        public int level() {
            return level;
        }
    }

    /** Từ được hỏi, chỉ lộ cho học viên sau khi trả lời. */
    public record Word(long cardId, String word, String meaning, String example) {}

    /** id là vị trí sau khi xáo, không phải mã thẻ: mã thẻ sẽ lộ đáp án. */
    public record Option(int id, String text, Long imageAssetId) {}

    /** option: dạng chọn; matches: từ -> nghĩa; text: Xếp chữ, Điền từ. */
    public record Key(Integer option, Map<Integer, Integer> matches, String text) {}

    /**
     * retryOf: câu gốc mà câu này hỏi lại (null = lần hỏi đầu). word, meaning, sentence: phần đề hiện cho học viên.
     * items: các từ của Nối cặp. options: lựa chọn, nghĩa của Nối cặp hoặc chữ cái đã xáo của Xếp chữ.
     */
    public record Question(int id, Kind kind, Integer retryOf, List<Word> words, String word, String meaning, String sentence,
                           Long audioAssetId, List<Option> items, List<Option> options, Key key) {

        public Question numbered(int newId, Integer newRetryOf) {
            return new Question(newId, kind, newRetryOf, words, word, meaning, sentence, audioAssetId, items, options, key);
        }
    }

    /** Mỗi dạng dùng đúng một trường: option, matches (từ -> nghĩa), order (chữ cái theo thứ tự xếp) hoặc text. */
    public record Answer(Integer option, Map<Integer, Integer> matches, List<Integer> order, String text) {

        /** Có hơn một trường: từ chối để không lưu dữ liệu thừa vào phiên. */
        public boolean ambiguous() {
            return Stream.of(option, matches, order, text).filter(Objects::nonNull).count() > 1;
        }
    }

    /** Một câu đã trả lời. correctCards: các từ đúng. answer null khi bỏ qua. Lưu trong phiên (jsonb). */
    public record Outcome(Answer answer, boolean skipped, Set<Long> correctCards) {}

    /** Kết quả luyện trước đây của một thẻ. */
    public record CardStat(int correctCount, boolean lastCorrect, Instant lastPracticedAt) {}
}
