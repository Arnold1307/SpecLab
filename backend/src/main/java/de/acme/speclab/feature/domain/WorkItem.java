package de.acme.speclab.feature.domain;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.shared.Stage;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "work_item")
public class WorkItem {
    @Id private UUID id = UUID.randomUUID();

    @Column(name = "project_id", nullable = false)
    private UUID projectId = WorkItemView.DEFAULT_PROJECT_ID;

    private String key;
    private String type;
    private String category;
    private String priority;
    private String title;
    private String description;
    @Column(name = "change_name") private String changeName;
    @Enumerated(EnumType.STRING) private Stage stage;
    @Column(name = "stage_hint") private String stageHint;
    @Column(name = "ticket_status") private String ticketStatus;
    private String origin;
    @Column(name = "created_by") private String createdBy;
    @Column(name = "created_at") private Instant createdAt = Instant.now();
    @Column(name = "updated_at") private Instant updatedAt = Instant.now();
    @Version private long version;

    protected WorkItem() {}

    public static WorkItem fromTicket(String key, String title, String description, String category,
                                      String priority, String changeName, String createdBy, UUID projectId) {
        WorkItem w = new WorkItem();
        w.key = key; w.type = "FEATURE"; w.category = category; w.priority = priority;
        w.title = title; w.description = description; w.changeName = changeName;
        w.stage = Stage.DRAFT; w.stageHint = "Werkstatt starten"; w.ticketStatus = Stage.DRAFT.jiraStatus();
        w.origin = "JIRA"; w.createdBy = createdBy;
        if (projectId != null) {
            w.projectId = projectId;
        }
        return w;
    }

    public static WorkItem fromTicket(String key, String title, String description, String category,
                                      String priority, String changeName, String createdBy) {
        return fromTicket(key, title, description, category, priority, changeName, createdBy, WorkItemView.DEFAULT_PROJECT_ID);
    }

    public static WorkItem fromIdea(String ideaRef, String title, String description,
                                    String changeName, String createdBy, UUID projectId) {
        WorkItem workItem = new WorkItem();
        workItem.key = ideaRef;
        workItem.type = "FEATURE";
        workItem.category = "FEATURE";
        workItem.priority = "MEDIUM";
        workItem.title = title;
        workItem.description = description;
        workItem.changeName = changeName;
        workItem.stage = Stage.DRAFT;
        workItem.stageHint = "Lodestar-Idee angenommen";
        workItem.ticketStatus = Stage.DRAFT.jiraStatus();
        workItem.origin = "ACCEPTANCE";
        workItem.createdBy = createdBy;
        workItem.projectId = projectId;
        return workItem;
    }

    public void moveTo(Stage to) {
        this.stage = to; this.ticketStatus = to.jiraStatus(); this.updatedAt = Instant.now();
        if (to == Stage.APPROVAL) this.stageHint = "Wartet auf Freigabe";
        if (to == Stage.IMPLEMENTATION) this.stageHint = "Coding-Agent startet";
        if (to == Stage.DRAFT) this.stageHint = "Änderungen angefordert";
    }

    public void hint(String hint) { this.stageHint = hint; this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public void setProjectId(UUID projectId) {
        if (projectId != null) {
            this.projectId = projectId;
            this.updatedAt = Instant.now();
        }
    }
    public String getKey() { return key; }
    public String getCategory() { return category; }
    public String getPriority() { return priority; }
    public String getTitle() { return title; }
    public Stage getStage() { return stage; }

    public WorkItemView view() {
        return new WorkItemView(id, projectId, key, type, category, priority, title, description, changeName, stage,
                stageHint, ticketStatus, origin, createdBy, createdAt, updatedAt);
    }
}
