package de.acme.speclab.audit.application;

import java.util.Arrays;

/** A single unified hunk, retaining all changed lines between the common prefix and suffix. */
final class TraceContentDiff {
    private TraceContentDiff() {}

    static String between(String before, String after, int previousVersion, int currentVersion) {
        if (before.equals(after)) return "";
        String[] oldLines = before.isEmpty() ? new String[0] : before.split("\n", -1);
        String[] newLines = after.isEmpty() ? new String[0] : after.split("\n", -1);
        int start = 0;
        while (start < oldLines.length && start < newLines.length && oldLines[start].equals(newLines[start])) start++;
        int oldEnd = oldLines.length;
        int newEnd = newLines.length;
        while (oldEnd > start && newEnd > start && oldLines[oldEnd - 1].equals(newLines[newEnd - 1])) { oldEnd--; newEnd--; }
        int oldCount = oldEnd - start;
        int newCount = newEnd - start;
        StringBuilder diff = new StringBuilder("--- v" + previousVersion + "\n+++ v" + currentVersion + "\n");
        diff.append("@@ -").append(oldCount == 0 ? start : start + 1).append(',').append(oldCount)
                .append(" +").append(newCount == 0 ? start : start + 1).append(',').append(newCount).append(" @@\n");
        Arrays.stream(oldLines, start, oldEnd).forEach(line -> diff.append('-').append(line).append('\n'));
        Arrays.stream(newLines, start, newEnd).forEach(line -> diff.append('+').append(line).append('\n'));
        return diff.toString();
    }
}
