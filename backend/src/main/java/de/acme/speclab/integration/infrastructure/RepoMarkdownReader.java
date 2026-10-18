package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.RepoDocument;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Liest die Markdown-Dokumente des Repositorys: {@code *.md} im Wurzelverzeichnis (README.md, CLAUDE.md)
 * und {@code docs/**}{@code /*.md}. Mehr wird nicht gelesen, damit Pfade nur aus dieser Auswahl stammen.
 */
@Component
public class RepoMarkdownReader {
    private static final Logger log = LoggerFactory.getLogger(RepoMarkdownReader.class);
    /** Spalte local_wiki_page.path ist varchar(120). */
    static final int MAX_PATH_LENGTH = 120;
    private static final long MAX_BYTES = 512L * 1024;
    private static final int TITLE_LENGTH = 200;

    private final Path root;

    public RepoMarkdownReader(@Value("${speclab.knowledge.repo-root:}") String configuredRoot) {
        this.root = resolveRoot(configuredRoot);
    }

    /** Alle Dokumente, sortiert nach Pfad. Ohne gefundenes Repository ist die Liste leer. */
    public List<RepoDocument> readAll() {
        if (root == null) return List.of();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> top = Files.list(root)) {
            top.filter(Files::isRegularFile).filter(RepoMarkdownReader::isMarkdown).forEach(files::add);
            Path docs = root.resolve("docs");
            if (Files.isDirectory(docs)) {
                try (Stream<Path> walk = Files.walk(docs)) {
                    walk.filter(Files::isRegularFile).filter(RepoMarkdownReader::isMarkdown).forEach(files::add);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Repository konnte nicht gelesen werden: " + root, e);
        }
        return files.stream().map(this::toDocument).flatMap(Optional::stream)
                .sorted((a, b) -> a.path().compareTo(b.path())).toList();
    }

    private Optional<RepoDocument> toDocument(Path file) {
        String path = root.relativize(file).toString().replace('\\', '/');
        if (path.length() > MAX_PATH_LENGTH) {
            log.warn("Dokument übersprungen, Pfad länger als {} Zeichen: {}", MAX_PATH_LENGTH, path);
            return Optional.empty();
        }
        try {
            if (Files.size(file) > MAX_BYTES) {
                log.warn("Dokument übersprungen, größer als {} KB: {}", MAX_BYTES / 1024, path);
                return Optional.empty();
            }
            String content = Files.readString(file, StandardCharsets.UTF_8);
            return Optional.of(new RepoDocument(path, titleOf(content, file), content, hashOf(content)));
        } catch (IOException e) {
            log.warn("Dokument übersprungen, nicht als UTF-8 lesbar: {}", path);
            return Optional.empty();
        }
    }

    /** Erste Überschrift der Ebene 1, sonst der Dateiname ohne Endung. */
    private static String titleOf(String content, Path file) {
        String title = content.lines().filter(line -> line.startsWith("# ")).findFirst()
                .map(line -> line.substring(2).trim())
                .orElseGet(() -> file.getFileName().toString().replaceFirst("(?i)\\.md$", ""));
        return title.length() > TITLE_LENGTH ? title.substring(0, TITLE_LENGTH) : title;
    }

    /** Die ersten 12 Hex-Stellen des SHA-256 identifizieren die Fassung (passt in commit_hash varchar(12)). */
    static String hashOf(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 nicht verfügbar", e);
        }
    }

    private static boolean isMarkdown(Path file) {
        return file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".md");
    }

    /** Konfigurierte Wurzel, sonst die erste Ebene ab dem Arbeitsverzeichnis (bis 4 hoch) mit README.md und docs/. */
    private static Path resolveRoot(String configuredRoot) {
        if (configuredRoot != null && !configuredRoot.isBlank()) {
            return Path.of(configuredRoot).toAbsolutePath().normalize();
        }
        Path dir = Path.of("").toAbsolutePath();
        for (int level = 0; level < 4 && dir != null; level++, dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve("README.md")) && Files.isDirectory(dir.resolve("docs"))) {
                return dir;
            }
        }
        log.info("Kein Repository-Wurzelverzeichnis gefunden: Die Wissensbasis hat keine Quelldokumente");
        return null;
    }
}
