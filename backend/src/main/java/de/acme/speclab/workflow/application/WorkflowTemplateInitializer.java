package de.acme.speclab.workflow.application;

import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Component
public class WorkflowTemplateInitializer {
    private static final Logger log = LoggerFactory.getLogger(WorkflowTemplateInitializer.class);

    private final TemplateService templateService;
    private final WorkflowTemplateRepository templateRepository;

    public WorkflowTemplateInitializer(TemplateService templateService, WorkflowTemplateRepository templateRepository) {
        this.templateService = templateService;
        this.templateRepository = templateRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeBuiltInTemplates() {
        Map<String, String> rawTemplates = templateService.loadBuiltInRaw();
        for (Map.Entry<String, String> entry : rawTemplates.entrySet()) {
            String templateKey = entry.getKey();
            if (!templateRepository.existsByTemplateKey(templateKey)) {
                try {
                    WorkflowTemplateDefinition def = templateService.parse(entry.getValue());
                    WorkflowTemplate entity = new WorkflowTemplate(
                            UUID.randomUUID(),
                            def.id(),
                            def.name(),
                            def.version(),
                            entry.getValue(),
                            Instant.now(),
                            Instant.now()
                    );
                    templateRepository.save(entity);
                    log.info("Initialized built-in workflow template: {}", templateKey);
                } catch (Exception e) {
                    log.error("Failed to seed template {}: {}", templateKey, e.getMessage(), e);
                }
            }
        }
    }
}
