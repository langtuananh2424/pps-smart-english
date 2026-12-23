package com.pps.smartenglish.exercise.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pps.smartenglish.exercise.config.ExamBandConfig;
import com.pps.smartenglish.exercise.config.ExamBandProperties;
import com.pps.smartenglish.exercise.domain.QuestionBank;
import com.pps.smartenglish.exercise.domain.StudentAttempt;
import com.pps.smartenglish.exercise.grading.GraderRegistry;
import com.pps.smartenglish.exercise.repository.ExamBandRuleRepository;
import com.pps.smartenglish.exercise.repository.QuestionBankRepository;
import com.pps.smartenglish.exercise.repository.QuestionRepository;
import com.pps.smartenglish.exercise.repository.StudentAnswerRepository;
import com.pps.smartenglish.exercise.repository.StudentAttemptRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ExamBandsUnitTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(ExamBandConfig.class);

    private static Stream<QuestionBank> banksOutsideDefaultScope() {
        return Stream.of(new QuestionBank(1L, 1L, "Bài luyện", false), QuestionBank.placement("Đầu vào", 600, QuestionBank.IELTS));
    }

    @ParameterizedTest
    @MethodSource("banksOutsideDefaultScope")
    void skipsQuestionQueriesWhenBankWithoutRulesIsOutsideDefaultScope(QuestionBank bank) {
        context.run(app -> {
            var banks = mock(QuestionBankRepository.class);
            var questions = mock(QuestionRepository.class);
            var answers = mock(StudentAnswerRepository.class);
            var bands = new ExamBands(mock(ExamBandRuleRepository.class), banks, questions, answers,
                    mock(StudentAttemptRepository.class), mock(GraderRegistry.class), app.getBean(ExamBandProperties.class));
            when(banks.findById(2L)).thenReturn(Optional.of(bank));

            assertThat(bands.of(new StudentAttempt(1L, 2L, Instant.EPOCH, null))).isNull();
            verifyNoInteractions(questions, answers);
        });
    }

    @Test
    void usesHighestMatchingThresholdAndReturnsZeroBelowTheFirstRule() {
        var table = new TreeMap<>(Map.of(25, new BigDecimal("2.5"), 70, new BigDecimal("6.5"), 100, new BigDecimal("8.5")));
        assertThat(ExamBands.bandFor(table, BigDecimal.ZERO)).isEqualByComparingTo("0.0");
        assertThat(ExamBands.bandFor(table, new BigDecimal("69.99"))).isEqualByComparingTo("2.5");
        assertThat(ExamBands.bandFor(table, new BigDecimal("70"))).isEqualByComparingTo("6.5");
        assertThat(ExamBands.bandFor(table, new BigDecimal("100"))).isEqualByComparingTo("8.5");
    }

    @Test
    void defaultFollowsD199AtAndJustBelowEachThreshold() {
        context.run(app -> {
            var table = app.getBean(ExamBandProperties.class).writingTable();
            assertThat(ExamBands.bandFor(table, BigDecimal.ZERO)).isEqualByComparingTo("0.0");
            for (int halfBands = 1; halfBands <= 18; halfBands++) {
                var threshold = BigDecimal.valueOf((long) Math.ceil(halfBands * 100.0 / 18));
                var band = BigDecimal.valueOf(halfBands * 5L, 1);
                assertThat(ExamBands.bandFor(table, threshold)).as("percent %s", threshold).isEqualByComparingTo(band);
                assertThat(ExamBands.bandFor(table, threshold.subtract(new BigDecimal("0.01"))))
                        .as("just below %s", threshold).isEqualByComparingTo(band.subtract(new BigDecimal("0.5")));
            }
        });
    }

    @Test
    void configuredThresholdsReplaceTheDefaults() {
        context.withPropertyValues("app.exam-band.writing-default=0,5,11,17,23,28,34,39,45,50,56,62,67,73,78,84,89,95,100")
                .run(app -> assertThat(ExamBands.bandFor(app.getBean(ExamBandProperties.class).writingTable(), new BigDecimal("5")))
                        .isEqualByComparingTo("0.5"));
    }

    @Test
    void rejectsInvalidThresholds() {
        var thresholds = new ArrayList<>(List.of(0, 6, 12, 17, 23, 28, 34, 39, 45, 50, 56, 62, 67, 73, 78, 84, 89, 95, 100)
                .stream().map(BigDecimal::valueOf).toList());
        thresholds.set(2, BigDecimal.valueOf(5));
        assertThatThrownBy(() -> new ExamBandProperties(thresholds)).hasMessageContaining("app.exam-band.writing-default");
        thresholds.set(2, BigDecimal.valueOf(12));
        thresholds.set(18, new BigDecimal("100.1"));
        assertThatThrownBy(() -> new ExamBandProperties(thresholds)).hasMessageContaining("app.exam-band.writing-default");
        context.withPropertyValues("app.exam-band.writing-default=0,6,6,17,23,28,34,39,45,50,56,62,67,73,78,84,89,95,100")
                .run(app -> assertThat(app.getStartupFailure()).hasRootCauseMessage(
                        "app.exam-band.writing-default needs strictly increasing whole thresholds within 0-100%"));
    }
}
