package de.acme.speclab.spec.domain;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "spec_version")
public class SpecVersion {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "work_item_id") private UUID workItemId;
    @Column(name = "version_no") private int versionNo;
    @Enumerated(EnumType.STRING) private SpecStatus status = SpecStatus.DRAFT;
    private String why = "";
    private String what = "";
    @Column(name = "design_md") private String designMd = "";
    @Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb")
    @Column(columnDefinition = "jsonb") private List<String> assumptions = new ArrayList<>();
    private boolean outdated;
    @Column(name = "changes_requested") private boolean changesRequested;
    @Column(name = "merge_request_ref") private String mergeRequestRef;
    @Column(name = "created_at") private Instant createdAt = Instant.now();
    @Column(name = "created_by") private String createdBy;
    @Version private long version;

    @OneToMany(mappedBy = "specVersion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq ASC")
    private List<Requirement> requirements = new ArrayList<>();

    @OneToMany(mappedBy = "specVersion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq ASC")
    private List<SpecTask> tasks = new ArrayList<>();

    protected SpecVersion() {}
    public SpecVersion(UUID workItemId, int versionNo) { this.workItemId = workItemId; this.versionNo = versionNo; }

    public void requireEditable() {
        if (status != SpecStatus.DRAFT)
            throw new DomainRuleViolation("Diese Version ist eingereicht und kann nicht mehr bearbeitet werden.");
    }

    public void setTexts(String why, String what, String designMd) {
        this.why = why; this.what = what; this.designMd = designMd == null ? "" : designMd;
    }

    public void setAssumptions(List<String> assumptions) {
        this.assumptions = assumptions == null ? new ArrayList<>() : new ArrayList<>(assumptions);
    }

    public Requirement addRequirement(String capability, String title, String text) {
        return addRequirement(capability, title, text, List.of());
    }

    public Requirement addRequirement(String capability, String title, String text, List<String> sources) {
        Requirement r = new Requirement(this, capability, title, text, requirements.size() + 1, sources);
        requirements.add(r);
        return r;
    }

    public SpecTask addTask(String text) {
        SpecTask t = new SpecTask(this, tasks.size() + 1, text);
        tasks.add(t);
        return t;
    }

    public void clearGenerated() { requirements.clear(); tasks.clear(); }

    public int nextCriterionNumber() {
        return requirements.stream()
                .flatMap(r -> r.getScenarios().stream())
                .map(Scenario::getCriterionNumber)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 1;
    }

    public SpecVersion copyAsNext() {
        SpecVersion next = new SpecVersion(workItemId, versionNo + 1);
        next.setTexts(why, what, designMd);
        next.setAssumptions(assumptions);
        for (Requirement r : requirements) {
            Requirement nr = next.addRequirement(r.getCapability(), r.getTitle(), r.getText(), r.getSources());
            nr.keepKeyFrom(r);
            r.getScenarios().stream().sorted(Comparator.comparingInt(Scenario::getSeq))
                    .forEach(s -> {
                        Scenario ns = nr.addScenario(s.getTitle(), s.getGiven(), s.getWhen(), s.getThen(), s.getOrigin(), s.getDecisionTopics());
                        ns.keepKeyFrom(s);
                    });
        }
        tasks.forEach(t -> next.addTask(t.getText()));
        return next;
    }

    public void submit() { this.status = SpecStatus.IN_REVIEW; }
    public void approve() { this.status = SpecStatus.APPROVED; }
    public void archive() { this.status = SpecStatus.ARCHIVED; }
    /** Ersetzt die Version ohne Ablehnung durch eine Überarbeitung (keine Ablehnung, bleibt exportierbar). */
    public void supersede() { this.status = SpecStatus.SUPERSEDED; }
    public void supersedeAfterChanges() { this.status = SpecStatus.SUPERSEDED; this.changesRequested = true; }
    public void markOutdated(boolean v) { this.outdated = v; }

    public UUID getId() { return id; }
    public UUID getWorkItemId() { return workItemId; }
    public int getVersionNo() { return versionNo; }
    public SpecStatus getStatus() { return status; }
    public String getWhy() { return why; }
    public String getWhat() { return what; }
    public String getDesignMd() { return designMd; }
    public List<String> getAssumptions() { return assumptions; }
    public boolean isOutdated() { return outdated; }
    public boolean isChangesRequested() { return changesRequested; }
    public String getMergeRequestRef() { return mergeRequestRef; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy() { return createdBy; }
    public void recordAuthorIfAbsent(String personaId) { if (createdBy == null) createdBy = personaId; }
    public List<Requirement> getRequirements() { return requirements; }
    public List<SpecTask> getTasks() { return tasks; }
}
