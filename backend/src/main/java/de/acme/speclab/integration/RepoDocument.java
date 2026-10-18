package de.acme.speclab.integration;

/** Eine Markdown-Datei aus dem Repository. {@code contentHash} ist die Version, unter der sie in der Wissensbasis steht. */
public record RepoDocument(String path, String title, String contentMd, String contentHash) {}
