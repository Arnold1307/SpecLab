package de.acme.speclab.ai;

/** Public seam for the settings module: applies a new AI connection without restart. */
public interface AiConnectionUpdater {
    /** Rebuilds the AI client from the given values and switches to it. Keeps the old one if the rebuild fails. */
    void apply(String baseUrl, String apiKey, String model);
}
