package de.acme.speclab.ai.application;

import de.acme.speclab.ai.ModelCatalog;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import java.util.Arrays;
import java.util.List;

/** Admin catalog persists separately from credentials; all secrets stay in encrypted app_settings. */
@Service
public class ModelCatalogSettings {
    private final JdbcClient db;
    private final ModelCatalog catalog;
    private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
    public ModelCatalogSettings(JdbcClient db, ModelCatalog catalog) { this.db = db; this.catalog = catalog; }
    @EventListener(ApplicationReadyEvent.class)
    public void restore() {
        db.sql("SELECT configuration FROM ai_model_catalog WHERE id = 1").query(String.class).optional()
            .ifPresent(value -> catalog.replace(Arrays.asList(json.readValue(value, ModelCatalog.Entry[].class))));
    }
    public synchronized void save(List<ModelCatalog.Entry> entries) {
        // Validate the complete replacement before storing or publishing it.
        new ModelCatalog(entries);
        db.sql("INSERT INTO ai_model_catalog (id, configuration) VALUES (1, :value) "
            + "ON CONFLICT (id) DO UPDATE SET configuration = :value")
            .param("value", json.writeValueAsString(entries)).update();
        catalog.replace(entries);
    }
}
