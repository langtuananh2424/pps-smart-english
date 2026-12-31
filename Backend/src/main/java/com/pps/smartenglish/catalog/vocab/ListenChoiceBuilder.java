package com.pps.smartenglish.catalog.vocab;

import com.pps.smartenglish.catalog.dto.VocabDtos.Kind;
import com.pps.smartenglish.catalog.dto.VocabDtos.Question;
import java.util.List;
import java.util.Optional;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;

/** Nghe chọn từ: chỉ dùng file audio của thẻ (FR-LMS-07), đáp án nhiễu ưu tiên từ viết gần giống. */
@Component
class ListenChoiceBuilder extends ChoiceBuilder {

    /** So tối đa bấy nhiêu ký tự: cụm dài không cần chính xác hơn. */
    private static final int MAX_COMPARED = 30;

    @Override
    public Kind kind() {
        return Kind.LISTEN_CHOICE;
    }

    @Override
    public Optional<Question> build(VocabCard card, List<VocabCard> others, RandomGenerator random) {
        return card.card().audioAssetId() == null ? Optional.empty() : super.build(card, others, random);
    }

    /** Đáp án nhiễu chỉ hiện chữ nên không cần audio. */
    @Override
    protected boolean usable(VocabCard card) {
        return true;
    }

    @Override
    protected boolean compatible(VocabCard a, VocabCard b) {
        return a.distinctFrom(b) && !a.sameSound(b);
    }

    @Override
    protected int distance(VocabCard card, VocabCard other) {
        return editDistance(card.key(), other.key()) * 2 + super.distance(card, other);
    }

    @Override
    protected String text(VocabCard card) {
        return card.card().word();
    }

    @Override
    protected String shownWord(VocabCard card) {
        return null; // hiện chữ là lộ đáp án
    }

    @Override
    protected Long audio(VocabCard card) {
        return card.card().audioAssetId();
    }

    private static int editDistance(String a, String b) {
        int n = Math.min(a.length(), MAX_COMPARED);
        int m = Math.min(b.length(), MAX_COMPARED);
        int[] row = new int[m + 1];
        for (int j = 0; j <= m; j++) {
            row[j] = j;
        }
        for (int i = 1; i <= n; i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j <= m; j++) {
                int cost = diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                diagonal = row[j];
                row[j] = Math.min(cost, Math.min(row[j], row[j - 1]) + 1);
            }
        }
        return row[m];
    }
}
