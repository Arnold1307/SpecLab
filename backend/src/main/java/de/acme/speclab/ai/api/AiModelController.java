package de.acme.speclab.ai.api;

import de.acme.speclab.ai.*;
import de.acme.speclab.persona.CurrentPersona;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/** Freigegebene KI-Modelle für die Auswahl in der Oberfläche. */
@RestController
@RequestMapping("/api/ai/models")
public class AiModelController {

    public record ModelView(String provider, String model, String label, List<String> capabilities, boolean isDefault) {}

    private final ModelCatalog catalog;

    private final ModelChoices choices;
    private final CurrentPersona persona;
    public AiModelController(ModelCatalog catalog, ModelChoices choices, CurrentPersona persona) {
        this.catalog = catalog; this.choices = choices; this.persona = persona;
    }
    @GetMapping("/selection/{purpose}")
    public ModelRef selected(@PathVariable LlmPurpose purpose) { return choices.selected(persona.get().id(), purpose); }
    @PutMapping("/selection/{purpose}")
    public ModelRef select(@PathVariable LlmPurpose purpose, @RequestBody ModelRef ref) {
        return choices.choose(persona.get().id(), purpose, ref);
    }

    @GetMapping
    public List<ModelView> list(@RequestParam(required = false) LlmPurpose purpose) {
        var available = purpose == null ? catalog.all() : catalog.forPurpose(purpose);
        var defaultRef = available.isEmpty() ? null : available.get(0).ref();
        return available.stream()
                .map(e -> new ModelView(e.provider(), e.model(), e.label(), e.capabilities(), e.ref().equals(defaultRef)))
                .toList();
    }
}
