package de.acme.speclab.ai.application;

import de.acme.speclab.ai.ModelCatalog;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "speclab.ai")
public record AiModelsProperties(List<ModelCatalog.Entry> models) {}
