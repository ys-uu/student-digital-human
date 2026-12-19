package com.edu.aitutor.module.homework.service;

import org.junit.jupiter.api.Test;

import static com.edu.aitutor.module.homework.service.HomeworkRules.matches;
import static org.junit.jupiter.api.Assertions.*;

class HomeworkRulesTest {
    @Test
    void normalizesSingleChoiceAndJudgment() {
        assertTrue(matches(1, "B", " ｂ "));
        assertTrue(matches(3, "正确", "true"));
        assertFalse(matches(3, "错", "对"));
        assertFalse(matches(1, "A", ""));
    }

    @Test
    void multiSelectRequiresExactlyTheExpectedSet() {
        assertTrue(matches(2, "A,C", "ｃ、ａ"));
        assertFalse(matches(2, "AC", "A"));
        assertFalse(matches(2, "AC", "ABC"));
        assertFalse(matches(2, "AC", "1,3"));
    }

    @Test
    void fillAcceptsAlternativesAndBoundsNumericComparison() {
        assertTrue(matches(4, "New York|纽约", "new york"));
        assertTrue(matches(4, "1", "1.000001"));
        assertFalse(matches(4, "1", "1.000002"));
        assertFalse(matches(4, "1", "1e2147483647"));
    }
}
