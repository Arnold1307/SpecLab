package de.acme.speclab.spec;

/** Work item key and version number of a spec version that an API token may export. */
public record SpecExportRef(String workItemKey, int versionNo) {}
