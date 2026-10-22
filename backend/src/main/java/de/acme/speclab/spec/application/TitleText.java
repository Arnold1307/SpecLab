package de.acme.speclab.spec.application;

import java.util.regex.Pattern;

/** Macht einen Titel zu einer einzeiligen Zeichenkette: Zeilenumbrüche und Trenner werden zu Leerzeichen. */
final class TitleText {
    // Zeilenumbrüche, Unicode-Zeilen- und Absatztrenner, Vorschub- und Vertikaltabulator, NEL
    private static final Pattern LINE_BREAKS = Pattern.compile("\s*[\r\n\f\u000B\u0085\u2028\u2029]+\s*");

    private TitleText() {}

    static String oneLine(String raw, int maxCodePoints) {
        String oneLine = LINE_BREAKS.matcher(raw == null ? "" : raw).replaceAll(" ").trim();
        if (oneLine.codePointCount(0, oneLine.length()) <= maxCodePoints) return oneLine;
        int end = oneLine.offsetByCodePoints(0, maxCodePoints);
        return oneLine.substring(0, end);
    }
}
