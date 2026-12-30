package de.acme.speclab.integration;

public record MergeRequestRef(int iid, String url) {
    public String label() { return "!" + iid; }
}
