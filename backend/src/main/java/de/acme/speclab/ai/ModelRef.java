package de.acme.speclab.ai;

/** Ein konkretes Modell bei einem Anbieter, z. B. anthropic / claude-sonnet-5. */
public record ModelRef(String provider, String model) {
    public ModelRef {
        if (provider == null || provider.isBlank() || model == null || model.isBlank()) {
            throw new IllegalArgumentException("Anbieter und Modell sind Pflicht.");
        }
    }
}
