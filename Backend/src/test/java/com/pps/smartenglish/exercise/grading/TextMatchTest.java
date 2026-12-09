package com.pps.smartenglish.exercise.grading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

class TextMatchTest {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    @Test
    void normalizesQuotesCaseUnicodeWhitespaceAndTrailingPunctuation() {
        assertEquals("'i quoted \"don't\"'", TextMatch.normalize("\u00a0‘I\t  QUOTED\u202f“DON’T”’ ! ; :,.?\u0085", false));
        assertEquals("cà phê à lá carte", TextMatch.normalize("CÀ PHÊ À LÁ CARTE!", false));
    }

    @Test
    void onlyDictationDropsPunctuationInsideText() {
        String given = "Don't: stop ,  yet; please, go!";
        assertEquals("don't: stop , yet; please, go", TextMatch.normalize(given, false));
        assertEquals("don't stop yet please go", TextMatch.normalize(given, true));
    }

    @Test
    void matchesBothSidesWithoutDroppingAccentsOrApostrophes() {
        var accepted = JSON.arrayNode().add("ĐỪNG\u00A0 FORGET D’ARTAGNAN !").add("Café.");
        assertTrue(TextMatch.matches(JSON.textNode("đừng forget d'Artagnan"), accepted));
        assertTrue(TextMatch.matches(JSON.textNode("CAFÉ"), accepted));
        assertFalse(TextMatch.matches(JSON.textNode("Cafe"), accepted));
        assertFalse(TextMatch.matches(JSON.textNode("dung forget d'Artagnan"), accepted));
        assertFalse(TextMatch.matches(JSON.textNode("đừng forget dartagnan"), accepted));
    }

    @Test
    void neverMatchesAnEmptyNormalizedAnswer() {
        String blank = " \u00a0 \t";
        assertEquals("", TextMatch.normalize(blank, false));
        assertEquals(0, TextMatch.wordCount(TextMatch.normalize(blank, false)));
        assertFalse(TextMatch.matches(JSON.textNode(blank), JSON.arrayNode().add("!?")));
        // dictation b\u1ecf h\u1ebft d\u1ea5u c\u00e2u n\u00ean chu\u1ed7i ch\u1ec9 d\u1ea5u c\u00e2u th\u00e0nh r\u1ed7ng v\u00e0 lu\u00f4n sai
        assertEquals("", TextMatch.normalize(" ; ", true));
        assertFalse(TextMatch.matches(JSON.textNode(" ; "), JSON.arrayNode().add(";"), true, null));
    }

    @Test
    void punctuationOnlyAnswerKeepsItsMarks() {
        assertEquals(";", TextMatch.normalize(" ; ", false));
        assertEquals(". , ! ? ; :", TextMatch.normalize(" \u00a0 . , ! ? ; : \t", false));
        var accepted = JSON.arrayNode().add(";");
        assertTrue(TextMatch.matches(JSON.textNode(" ; "), accepted));
        assertFalse(TextMatch.matches(JSON.textNode(","), accepted));
    }

    @Test
    void countsWordsAfterNormalizationAndEnforcesTheLimit() {
        String given = "Ice\u00a0  cream . ;\t";
        var accepted = JSON.arrayNode().add("ice cream");
        assertEquals(2, TextMatch.wordCount(TextMatch.normalize(given, false)));
        assertTrue(TextMatch.matches(JSON.textNode(given), accepted, false, 2L));
        assertFalse(TextMatch.matches(JSON.textNode(given), accepted, false, 1L));
        assertTrue(TextMatch.matches(JSON.textNode("ice , cream"), accepted, true, 2L));
    }

    @Test
    void checksRawAnswerLengthBeforeComparison() {
        var accepted = JSON.arrayNode().add("a");
        assertTrue(TextMatch.matches(JSON.textNode("a" + "!".repeat(1999)), accepted));
        assertFalse(TextMatch.matches(JSON.textNode("a" + "!".repeat(2000)), accepted));
    }
}
