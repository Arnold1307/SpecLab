package de.acme.speclab;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guardrail (removed in Phase C): the legacy persona request header must not reappear in
 * backend/src/test or backend/src/main. Exactly two files may contain the literal: this guard
 * itself (it names the needle) and CurrentPersonaTest (it must send the legacy header to prove
 * the header is ignored). The allowlist matches on file name.
 */
class NoXPersonaHeaderLeftTest {
    private static final String NEEDLE = "X-Persona";
    private static final Set<String> ALLOWED_FILE_NAMES =
            Set.of("NoXPersonaHeaderLeftTest.java", "CurrentPersonaTest.java");

    @Test
    void noLegacyHeaderUsageRemains() throws IOException {
        List<String> hits;
        try (Stream<Path> files = Stream.of(Path.of("src/test"), Path.of("src/main"))
                .filter(Files::exists)
                .flatMap(NoXPersonaHeaderLeftTest::walk)) {
            hits = files.filter(Files::isRegularFile)
                    .filter(p -> !ALLOWED_FILE_NAMES.contains(p.getFileName().toString()))
                    .filter(NoXPersonaHeaderLeftTest::containsNeedle)
                    .map(Path::toString)
                    .toList();
        }
        assertThat(hits).as("files still mentioning the legacy persona header").isEmpty();
    }

    private static Stream<Path> walk(Path root) {
        try {
            return Files.walk(root);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean containsNeedle(Path p) {
        try {
            return Files.readString(p).contains(NEEDLE);
        } catch (IOException e) {
            return false; // binary or unreadable file
        }
    }
}
