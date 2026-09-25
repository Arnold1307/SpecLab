package de.acme.speclab.release.domain;

import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "release")
public class Release {
    public enum Status {
        IN_DEMO, DEMO_DONE, IN_DEPLOYMENT, DEPLOYED, RELEASED
    }

    @Id private UUID id;
    @ManyToOne(fetch = LAZY) private WorkItem workItem;
    @ManyToOne(fetch = LAZY) private SpecVersion specVersion;
    @Enumerated(STRING) private Status status = Status.IN_DEMO;
    private LocalDateTime releasedAt;
    private LocalDateTime deployedToProdAt;
    private String mergeCommitSha;
    @Version private long version;

    public Release() {}
    public Release(WorkItem item, SpecVersion spec) {
        this.id = UUID.randomUUID();
        this.workItem = item;
        this.specVersion = spec;
    }

    // Getters and setters
    public UUID getId() { return id; }
    public WorkItem getWorkItem() { return workItem; }
    public SpecVersion getSpecVersion() { return specVersion; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public LocalDateTime getReleasedAt() { return releasedAt; }
    public void setReleasedAt(LocalDateTime releasedAt) { this.releasedAt = releasedAt; }
    public LocalDateTime getDeployedToProdAt() { return deployedToProdAt; }
    public void setDeployedToProdAt(LocalDateTime deployedToProdAt) { this.deployedToProdAt = deployedToProdAt; }
    public String getMergeCommitSha() { return mergeCommitSha; }
    public void setMergeCommitSha(String sha) { this.mergeCommitSha = sha; }
    public long getVersion() { return version; }
}
