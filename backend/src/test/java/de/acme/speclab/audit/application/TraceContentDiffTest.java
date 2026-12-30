package de.acme.speclab.audit.application;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class TraceContentDiffTest {
    @Test
    void showsReplacementWithoutDroppingSurroundingUnchangedLines() {
        assertThat(TraceContentDiff.between("heading\nold\nfooter", "heading\nnew\nfooter", 1, 2))
                .isEqualTo("--- v1\n+++ v2\n@@ -2,1 +2,1 @@\n-old\n+new\n");
    }

    @Test
    void preservesInsertionDeletionAndInitialVersionContent() {
        assertThat(TraceContentDiff.between("a\nc", "a\nb\nc", 1, 2)).contains("@@ -1,0 +2,1 @@\n+b\n");
        assertThat(TraceContentDiff.between("a\nb\nc", "a\nc", 2, 3)).contains("@@ -2,1 +1,0 @@\n-b\n");
        assertThat(TraceContentDiff.between("", "initial", 0, 1)).contains("+initial\n");
        assertThat(TraceContentDiff.between("same", "same", 1, 2)).isEmpty();
    }
}
