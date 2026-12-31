package com.pps.smartenglish.catalog.vocab;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** app.vocab-practice.* (FR-LMS-08): phần sinh câu. Hạn phiên và thời gian lưu nằm ở lms. */
@ConfigurationProperties(prefix = "app.vocab-practice")
public record VocabPracticeProperties(
        @DefaultValue("10") int wordsPerSession,
        @DefaultValue("4") int minCards,
        @DefaultValue("4") int matchPairs,
        @DefaultValue("8") int matchMinWords,
        @DefaultValue("1") int level2After,
        @DefaultValue("3") int level3After,
        @DefaultValue("3") int spellMinLength,
        @DefaultValue("12") int spellMaxLength) {

    public VocabPracticeProperties {
        // dưới 4 thẻ thì không dựng nổi câu 4 lựa chọn
        if (wordsPerSession < 1 || minCards < ChoiceBuilder.OPTIONS || matchPairs < 2 || matchMinWords < matchPairs || level2After < 1
                || level3After < level2After || spellMinLength < 2 || spellMaxLength < spellMinLength) {
            throw new IllegalArgumentException("app.vocab-practice");
        }
    }
}
