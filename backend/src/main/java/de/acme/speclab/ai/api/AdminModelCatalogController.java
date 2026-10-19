package de.acme.speclab.ai.api;

import de.acme.speclab.ai.ModelCatalog;
import de.acme.speclab.ai.application.ModelCatalogSettings;
import de.acme.speclab.shared.DomainRuleViolation;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/ai/models")
public class AdminModelCatalogController {
    private final ModelCatalog catalog;
    private final ModelCatalogSettings settings;
    public AdminModelCatalogController(ModelCatalog catalog, ModelCatalogSettings settings) { this.catalog = catalog; this.settings = settings; }
    @GetMapping public List<ModelCatalog.Entry> list() { return catalog.all(); }
    @PutMapping public List<ModelCatalog.Entry> replace(@RequestBody List<ModelCatalog.Entry> entries) {
        try { settings.save(entries); }
        catch (IllegalArgumentException e) { throw new DomainRuleViolation(e.getMessage()); }
        return catalog.all();
    }
}
