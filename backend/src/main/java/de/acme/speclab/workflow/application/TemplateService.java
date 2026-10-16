package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TemplateService {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern APPROVER = Pattern.compile("role:[a-z0-9]+(-[a-z0-9]+)*");

    private final String locationPattern;

    public TemplateService(@Value("classpath:workflows/*.json") String locationPattern) {
        this.locationPattern = locationPattern;
    }

    // Loads and validates every template matching the location pattern. A file that fails to
    // parse or validate fails the whole load, naming the file. A missing templates directory
    // means there are no built-in templates.
    public List<WorkflowTemplateDefinition> loadBuiltIn() {
        Resource[] resources;
        try {
            resources = new PathMatchingResourcePatternResolver().getResources(locationPattern);
        } catch (FileNotFoundException e) {
            return List.of();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot resolve workflow templates at " + locationPattern, e);
        }
        var templates = new ArrayList<WorkflowTemplateDefinition>();
        for (Resource resource : resources) {
            String content;
            try {
                content = resource.getContentAsString(StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read workflow template " + resource.getFilename(), e);
            }
            try {
                templates.add(parse(content));
            } catch (DomainRuleViolation e) {
                throw new DomainRuleViolation(resource.getFilename() + ": " + e.getMessage());
            }
        }
        return List.copyOf(templates);
    }

    public WorkflowTemplateDefinition parse(String json) {
        WorkflowTemplateDefinition template;
        try {
            template = JSON.readValue(json, WorkflowTemplateDefinition.class);
        } catch (JacksonException e) {
            throw new DomainRuleViolation("Invalid workflow template JSON: " + e.getMessage());
        }
        validate(template);
        return template;
    }

    private static void validate(WorkflowTemplateDefinition template) {
        List<WorkflowStage> stages = template.stages() == null ? List.of() : template.stages();
        if (stages.isEmpty()) {
            throw new DomainRuleViolation("Workflow template must define at least one stage");
        }
        var stageIds = new HashSet<String>();
        for (WorkflowStage stage : stages) {
            if (stage == null || stage.getId() == null || stage.getId().isBlank()) {
                throw new DomainRuleViolation("Stage id must not be blank");
            }
            if (!stageIds.add(stage.getId())) {
                throw new DomainRuleViolation("Duplicate stage id: " + stage.getId());
            }
            for (String approver : nullToEmpty(stage.getApprovers())) {
                if (approver == null || !APPROVER.matcher(approver).matches()) {
                    throw new DomainRuleViolation(
                        "Stage '" + stage.getId() + "': approver '" + approver + "' must match role:<name>");
                }
            }
            if (stage.getRequiredApprovals() < 0) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': requiredApprovals must be >= 0");
            }
            if (stage.getTimeout() != null && stage.getTimeout() < 0) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': timeout must be >= 0");
            }
        }
    }

    private static List<String> nullToEmpty(List<String> values) {
        return values == null ? List.of() : values;
    }
}
