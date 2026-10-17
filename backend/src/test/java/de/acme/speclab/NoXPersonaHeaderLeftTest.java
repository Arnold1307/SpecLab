package de.acme.speclab;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Guardrail (removed in Phase C): the legacy persona request header must not reappear in
 * backend/src/test or backend/src/main. This file is the only allowed hit.
 */
class NoXPersonaHeaderLeftTest {
    // Assembled so this file does not match itself; the literal stays out of every other file.
    private static final String NEEDLE = "X-" + "Persona";

    @Test
    void noLegacyHeaderUsageRemains() throws IOException {
        Path self = Path.of("src/test/java/de/acme/speclab/NoXPersonaHeaderLeftTest.java").toAbsolutePath().normalize();
        List<String> hits;
        try (Stream<Path> files = Stream.of(Path.of("src/test"), Path.of("src/main"))
                .filter(Files::exists)
                .flatMap(NoXPersonaHeaderLeftTest::walk)) {
            hits = files.filter(Files::isRegularFile)
                    .filter(p -> !p.toAbsolutePath().normalize().equals(self))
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
