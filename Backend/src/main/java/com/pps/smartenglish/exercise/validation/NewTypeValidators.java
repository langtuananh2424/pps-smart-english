package com.pps.smartenglish.exercise.validation;

import static com.pps.smartenglish.exercise.domain.QuestionType.*;

import java.util.Set;
import org.springframework.stereotype.Component;

/** D-154, D-157: validator các dạng chọn một giá trị trong layout; id lựa chọn chỉ kiểm chéo với layout ở GroupLayoutCheck. */
final class NewTypeValidators {

    private NewTypeValidators() {}

    @Component
    static class MatchInfo extends PickValidator { MatchInfo() { super(IELTS_MATCH_INFO, Set.of("statement"), "option"); } }

    @Component
    static class MatchHeadings extends PickValidator { MatchHeadings() { super(IELTS_MATCH_HEADINGS, Set.of("paragraph"), "option"); } }

    @Component
    static class MatchFeatures extends PickValidator { MatchFeatures() { super(IELTS_MATCH_FEATURES, Set.of("statement"), "option"); } }

    @Component
    static class MatchEndings extends PickValidator { MatchEndings() { super(IELTS_MATCH_ENDINGS, Set.of("stem"), "option"); } }

    @Component
    static class Matching extends PickValidator { Matching() { super(IELTS_MATCHING, Set.of("statement"), "option"); } }

    @Component
    static class MapLabel extends PickValidator { MapLabel() { super(IELTS_MAP, Set.of("label"), "option"); } }
}
