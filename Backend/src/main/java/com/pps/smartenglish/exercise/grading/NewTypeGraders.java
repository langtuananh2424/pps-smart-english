package com.pps.smartenglish.exercise.grading;

import static com.pps.smartenglish.exercise.domain.QuestionType.*;

import org.springframework.stereotype.Component;

/** D-154, D-157: các dạng IELTS chọn một giá trị; chỉ khác nhau ở kiểu và trường đáp án, phần chấm dùng chung ở PickGrader. */
final class NewTypeGraders {

    private NewTypeGraders() {}

    @Component
    static class MatchInfo extends PickGrader { MatchInfo() { super(IELTS_MATCH_INFO, "option"); } }

    @Component
    static class MatchHeadings extends PickGrader { MatchHeadings() { super(IELTS_MATCH_HEADINGS, "option"); } }

    @Component
    static class MatchFeatures extends PickGrader { MatchFeatures() { super(IELTS_MATCH_FEATURES, "option"); } }

    @Component
    static class MatchEndings extends PickGrader { MatchEndings() { super(IELTS_MATCH_ENDINGS, "option"); } }

    @Component
    static class Matching extends PickGrader { Matching() { super(IELTS_MATCHING, "option"); } }

    @Component
    static class MapLabel extends PickGrader { MapLabel() { super(IELTS_MAP, "option"); } }
}
