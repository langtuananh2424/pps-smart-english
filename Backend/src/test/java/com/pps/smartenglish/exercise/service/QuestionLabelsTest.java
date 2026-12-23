package com.pps.smartenglish.exercise.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pps.smartenglish.exercise.domain.QuestionType;
import com.pps.smartenglish.exercise.domain.SpeakingVariant;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** Mã tên dạng câu ghép động nên ErrorCatalogTest không bắt được: thêm dạng mới phải thêm khóa dịch. */
class QuestionLabelsTest {

    @Test
    void everyTypeAndVariantHasTheSameVietnameseLabel() throws IOException {
        Properties vi = new Properties();
        try (var in = new InputStreamReader(getClass().getResourceAsStream("/i18n/errors/exercise_vi.properties"), StandardCharsets.UTF_8)) {
            vi.load(in);
        }
        for (QuestionType t : QuestionType.values()) {
            assertThat(vi.getProperty(QuestionLabels.of(t).code())).isEqualTo(t.label());
        }
        for (SpeakingVariant v : SpeakingVariant.values()) {
            assertThat(vi.getProperty(QuestionLabels.of(QuestionType.SPEAKING, v.name()).code())).isEqualTo(v.label());
        }
    }
}
