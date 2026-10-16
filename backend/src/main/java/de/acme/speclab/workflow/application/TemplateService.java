package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.domain.WorkflowTemplateDefinition;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TemplateService {
    // Unknown keys must fail: a typo such as "approver" or "timout" would otherwise silently
    // weaken an approver gate or disable a timeout. Jackson 3 does not enforce this by default.
    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();
    private static final Pattern ROLE = Pattern.compile("role:[a-z0-9]+(-[a-z0-9]+)*");

    private final ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
    private final String locationPattern;

    public TemplateService(@Value("${speclab.workflows.location-pattern:classpath:workflows/*.json}") String locationPattern) {
        this.locationPattern = locationPattern;
    }

    // Loads and validates every template matching the location pattern. A file that fails to
    // parse or validate fails the whole load, naming the file. A missing location is a
    // configuration error and fails loudly; an existing location with no matching files is empty.
    public List<WorkflowTemplateDefinition> loadBuiltIn() {
        Resource[] resources;
        try {
            resources = resolver.getResources(locationPattern);
        } catch (FileNotFoundException e) {
            throw new IllegalStateException("Workflow template location does not exist: " + locationPattern, e);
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
                throw new DomainRuleViolation(resource.getFilename() + ": " + e.getMessage(), e);
            }
        }
        return List.copyOf(templates);
    }

    public Map<String, String> loadBuiltInRaw() {
        Resource[] resources;
        try {
            resources = resolver.getResources(locationPattern);
        } catch (FileNotFoundException e) {
            return Map.of();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot resolve workflow templates at " + locationPattern, e);
        }
        var map = new LinkedHashMap<String, String>();
        for (Resource resource : resources) {
            try {
                String content = resource.getContentAsString(StandardCharsets.UTF_8);
                WorkflowTemplateDefinition def = parse(content);
                map.put(def.id(), content);
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read workflow template " + resource.getFilename(), e);
            }
        }
        return Collections.unmodifiableMap(map);
    }

    public WorkflowTemplateDefinition parse(String json) {
        WorkflowTemplateDefinition template;
        try {
            template = JSON.readValue(json, WorkflowTemplateDefinition.class);
        } catch (UnrecognizedPropertyException e) {
            throw new DomainRuleViolation("Unknown key '" + e.getPropertyName() + "' in workflow template", e);
        } catch (JacksonException e) {
            throw new DomainRuleViolation("Invalid workflow template JSON: " + e.getOriginalMessage(), e);
        }
        validate(template);
        return template;
    }

    public String toJson(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new DomainRuleViolation("Failed to serialize template definition: " + e.getMessage(), e);
        }
    }

    static void validate(WorkflowTemplateDefinition template) {
        List<WorkflowStage> stages = nullToEmpty(template.stages());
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
            if (stage.getRequiredApprovals() < 0) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': requiredApprovals must be >= 0");
            }
            if (stage.getTimeout() != null && stage.getTimeout() < 0) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': timeout must be >= 0");
            }
            // The timeout job reads seconds only. Other units are rejected, not converted (YAGNI).
            if (stage.getTimeoutUnit() != null && !"seconds".equals(stage.getTimeoutUnit())) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': timeoutUnit must be 'seconds' (got '"
                        + stage.getTimeoutUnit() + "'); other units are not supported");
            }
            validateApprovers(stage);
            for (String role : nullToEmpty(stage.getEscalateTo())) {
                requireRoleFormat(stage, "escalateTo entry", role);
            }
        }
    }

    // When approvers are listed, the gate must be satisfiable by distinct people:
    // 1 <= requiredApprovals <= number of distinct approvers, and no approver may be listed twice.
    private static void validateApprovers(WorkflowStage stage) {
        List<String> approvers = nullToEmpty(stage.getApprovers());
        var distinct = new HashSet<String>();
        for (String approver : approvers) {
            requireRoleFormat(stage, "approver", approver);
            if (!distinct.add(approver)) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': duplicate approver '" + approver + "'");
            }
        }
        if (approvers.isEmpty()) {
            if (stage.getRequiredApprovals() > 0) {
                throw new DomainRuleViolation("Stage '" + stage.getId() + "': requiredApprovals must be 0 when no approvers are listed");
            }
            return;
        }
        if (stage.getRequiredApprovals() < 1) {
            throw new DomainRuleViolation(
                "Stage '" + stage.getId() + "': requiredApprovals must be >= 1 when approvers are listed");
        }
        if (stage.getRequiredApprovals() > distinct.size()) {
            throw new DomainRuleViolation("Stage '" + stage.getId() + "': requiredApprovals ("
                + stage.getRequiredApprovals() + ") must not exceed the number of distinct approvers ("
                + distinct.size() + ")");
        }
    }

    private static void requireRoleFormat(WorkflowStage stage, String field, String value) {
        if (value == null || !ROLE.matcher(value).matches()) {
            throw new DomainRuleViolation(
                "Stage '" + stage.getId() + "': " + field + " '" + value + "' must match role:<name>");
        }
    }

    private static <T> List<T> nullToEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }
}
