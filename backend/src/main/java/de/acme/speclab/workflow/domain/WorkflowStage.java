package de.acme.speclab.workflow.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

// Value object, parsed from the "stages" array of a workflow template definition (spec §4.1).
// Unknown keys are ignored so that a template written for a newer schema still loads.
@JsonIgnoreProperties(ignoreUnknown = true)
public class WorkflowStage {
    private String id;
    private String name;
    private String description;
    private List<String> approvers;
    private int requiredApprovals;
    private List<String> autoTransitionOn;
    // Null means "no timeout"; a primitive would silently turn an explicit null into 0.
    private Long timeout;
    private String timeoutUnit;
    private boolean escalateAfterTimeout;
    private List<String> escalateTo;
    private List<String> notifications;
    private String syncJiraStatus;

    public String getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public List<String> getApprovers() { return approvers; }
    public int getRequiredApprovals() { return requiredApprovals; }
    public List<String> getAutoTransitionOn() { return autoTransitionOn; }
    public Long getTimeout() { return timeout; }
    public String getTimeoutUnit() { return timeoutUnit; }
    public boolean isEscalateAfterTimeout() { return escalateAfterTimeout; }
    public List<String> getEscalateTo() { return escalateTo; }
    public List<String> getNotifications() { return notifications; }
    public String getSyncJiraStatus() { return syncJiraStatus; }
}
