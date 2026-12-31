package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TitleTextTest {

    @Test
    void lineBreaksAndSeparatorsBecomeSpaces() {
        assertThat(TitleText.oneLine("a\nb\r\nc d e\u0085f\fg\u000Bh", 200)).isEqualTo("a b c d e f g h");
    }

    @Test
    void injectedHeadingStaysInsideOneLine() {
        assertThat(TitleText.oneLine("x\n## Standards", 200)).isEqualTo("x ## Standards");
    }

    @Test
    void truncationNeverSplitsASurrogatePair() {
        String three = "😀😀😀";
        assertThat(TitleText.oneLine(three, 2)).isEqualTo("😀😀");
    }

    @Test
    void trimsAndKeepsShortTitles() {
        assertThat(TitleText.oneLine("  Login  ", 200)).isEqualTo("Login");
    }
}
