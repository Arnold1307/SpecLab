package de.acme.speclab.ai.api;

import de.acme.speclab.ai.ModelCatalog;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Freigegebene KI-Modelle für die Auswahl in der Oberfläche. */
@RestController
@RequestMapping("/api/ai/models")
public class AiModelController {

    public record ModelView(String provider, String model, String label, List<String> capabilities, boolean isDefault) {}

    private final ModelCatalog catalog;

    public AiModelController(ModelCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<ModelView> list() {
        var defaultRef = catalog.defaultRef();
        return catalog.all().stream()
                .map(e -> new ModelView(e.provider(), e.model(), e.label(), e.capabilities(), e.ref().equals(defaultRef)))
                .toList();
    }
}
