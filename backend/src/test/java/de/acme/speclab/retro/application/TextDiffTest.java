package de.acme.speclab.retro.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextDiffTest {
    @Test
    void reportsAddedAndRemovedLines() {
        assertThat(TextDiff.lines("a\nb", "a\nc")).isEqualTo("- b\n+ c");
    }

    @Test
    void identicalTextsYieldEmptyDiff() {
        assertThat(TextDiff.lines("a\nb", "a\nb")).isEmpty();
    }

    @Test
    void reportsPureAdditions() {
        assertThat(TextDiff.lines("a", "a\nb")).isEqualTo("+ b");
    }
}
