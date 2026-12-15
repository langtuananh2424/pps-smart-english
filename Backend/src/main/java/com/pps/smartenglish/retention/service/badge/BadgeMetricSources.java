package com.pps.smartenglish.retention.service.badge;

import static com.pps.smartenglish.retention.domain.BadgeMetric.EXERCISES;
import static com.pps.smartenglish.retention.domain.BadgeMetric.LESSONS;
import static com.pps.smartenglish.retention.domain.BadgeMetric.PERFECT_SCORES;
import static com.pps.smartenglish.retention.domain.BadgeMetric.STREAK_BEST;
import static com.pps.smartenglish.retention.domain.BadgeMetric.TOPICS;

import com.pps.smartenglish.retention.repository.BadgeMetricRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Nguồn chỉ số cho từng BadgeMetric (HV-GAME-07). */
@Configuration
class BadgeMetricSources {

    @Bean
    BadgeMetricSource streakBestSource(BadgeMetricRepository r) {
        return BadgeMetricSource.of(STREAK_BEST, r::streakBest);
    }

    @Bean
    BadgeMetricSource lessonsSource(BadgeMetricRepository r) {
        return BadgeMetricSource.of(LESSONS, r::lessonsCompleted);
    }

    @Bean
    BadgeMetricSource topicsSource(BadgeMetricRepository r) {
        return BadgeMetricSource.of(TOPICS, r::topicsCompleted);
    }

    @Bean
    BadgeMetricSource exercisesSource(BadgeMetricRepository r) {
        return BadgeMetricSource.of(EXERCISES, r::exercisesSubmitted);
    }

    @Bean
    BadgeMetricSource perfectScoresSource(BadgeMetricRepository r) {
        return BadgeMetricSource.of(PERFECT_SCORES, r::perfectBanks);
    }
}
