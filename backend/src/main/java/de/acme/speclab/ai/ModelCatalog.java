package de.acme.speclab.ai;

import java.util.List;
import java.util.Optional;

/** Freigegebene Modelle. Erster Eintrag ist der Standard. Quelle: speclab.ai.models. */
public class ModelCatalog {

    public record Entry(String provider, String model, String label, List<String> capabilities) {
        public ModelRef ref() { return new ModelRef(provider, model); }
    }

    private final List<Entry> entries;

    public ModelCatalog(List<Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            throw new IllegalStateException("Mindestens ein KI-Modell muss in speclab.ai.models freigegeben sein.");
        }
        this.entries = List.copyOf(entries);
    }

    public List<Entry> all() {
        return entries;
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
