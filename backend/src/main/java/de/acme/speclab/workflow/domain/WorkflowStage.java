package de.acme.speclab.workflow.domain;

import java.util.List;

// Value object, parsed from the "stages" array of a workflow template definition.
public class WorkflowStage {
    private String id;
    private String name;
    private String description;
    private List<String> approvers;
    private int requiredApprovals;
    private List<String> autoTransitionOn;
    private long timeout;
    private List<String> notifications;
    private String syncJiraStatus;

    public String getId() { return id; }
    public String getName() { return name; }
    public List<String> getApprovers() { return approvers; }
    public int getRequiredApprovals() { return requiredApprovals; }
    public List<String> getAutoTransitionOn() { return autoTransitionOn; }
    public long getTimeout() { return timeout; }
    public List<String> getNotifications() { return notifications; }
    public String getSyncJiraStatus() { return syncJiraStatus; }
}
