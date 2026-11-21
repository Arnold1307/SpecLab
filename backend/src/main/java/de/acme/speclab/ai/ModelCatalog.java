package de.acme.speclab.ai;

import java.util.List;
import java.util.Optional;

/** Freigegebene Modelle. Erster Eintrag ist der Standard. Quelle: speclab.ai.models. */
public class ModelCatalog {

    public record Entry(String provider, String model, String label, List<String> capabilities,
                        java.math.BigDecimal inputPricePerMillion, java.math.BigDecimal outputPricePerMillion) {
        public Entry(String provider, String model, String label, List<String> capabilities) {
            this(provider, model, label, capabilities, null, null);
        }
        @org.springframework.boot.context.properties.bind.ConstructorBinding
        public Entry { if (capabilities != null) capabilities = List.copyOf(capabilities); }
        public ModelRef ref() { return new ModelRef(provider, model); }
    }

    private static final java.util.Set<String> ALLOWED_PROVIDERS = java.util.Set.of("anthropic", "gateway");

    private volatile List<Entry> entries;

    public ModelCatalog(List<Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalStateException("Mindestens ein KI-Modell muss in speclab.ai.models freigegeben sein.");
        }
        replace(entries);
    }

    public synchronized void replace(List<Entry> candidates) {
        if (candidates == null || candidates.isEmpty()) throw new IllegalArgumentException("Mindestens ein Modell ist erforderlich.");
        java.util.Set<ModelRef> seen = new java.util.HashSet<>();
        for (Entry entry : candidates) {
            if (entry == null || !ALLOWED_PROVIDERS.contains(entry.provider()) || entry.label() == null || entry.label().isBlank()
                || entry.capabilities() == null || entry.capabilities().isEmpty()
                || !java.util.Set.of("text", "structured_output", "tool_use", "long_context").containsAll(entry.capabilities())
                || !seen.add(entry.ref()) || entry.inputPricePerMillion() != null && entry.inputPricePerMillion().signum() < 0
                || entry.outputPricePerMillion() != null && entry.outputPricePerMillion().signum() < 0)
                throw new IllegalArgumentException("Ungueltiger Modellkatalog: Anbieter muss anthropic oder gateway sein; Modelle muessen eindeutig sein.");
        }
        this.entries = List.copyOf(candidates);
    }
    public List<Entry> all() {
        return entries;
    }

    public List<Entry> forPurpose(LlmPurpose purpose) {
        String capability = switch (ModelChoices.phase(purpose)) {
            case SPEC_GENERATE, TICKETS -> "structured_output";
            default -> "text";
        };
        return entries.stream().filter(e -> e.capabilities() != null && e.capabilities().contains(capability)).toList();
    }
    public void requireAllowed(ModelRef ref, LlmPurpose purpose) {
        if (ref == null || forPurpose(purpose).stream().noneMatch(e -> e.ref().equals(ref)))
            throw new de.acme.speclab.shared.DomainRuleViolation("Das Modell ist fuer diese Phase nicht freigegeben.");
    }
    public ModelRef defaultRef() {
        return entries.get(0).ref();
    }

    public boolean allows(ModelRef ref) {
        return find(ref).isPresent();
    }

    public Optional<Entry> find(ModelRef ref) {
        return entries.stream().filter(e -> e.ref().equals(ref)).findFirst();
    }
}
