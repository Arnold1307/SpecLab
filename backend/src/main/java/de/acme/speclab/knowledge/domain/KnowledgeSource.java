package de.acme.speclab.knowledge.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "knowledge_source")
public class KnowledgeSource {

    @Id
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private KnowledgeKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private KnowledgeStatus status = KnowledgeStatus.ACCEPTED;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "size_chars", nullable = false)
    private int sizeChars;

    @Column(name = "created_by", nullable = false, length = 32)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "origin_work_item_id")
    private UUID originWorkItemId;

    @Column(name = "origin_spec_version_id")
    private UUID originSpecVersionId;

    @Column(name = "origin_release_id")
    private UUID originReleaseId;

    @Column(name = "origin_merge_request", length = 1000)
    private String originMergeRequest;

    @Column(name = "origin_commit_sha", length = 64)
    private String originCommitSha;

    @Column(name = "origin_retro_id")
    private UUID originRetroId;

    protected KnowledgeSource() {}

    public KnowledgeSource(UUID projectId, String title, KnowledgeKind kind, String fileName,
                           String content, String createdBy) {
        this(projectId, title, kind, fileName, content, createdBy, KnowledgeStatus.ACCEPTED);
    }

    public KnowledgeSource(UUID projectId, String title, KnowledgeKind kind, String fileName,
                           String content, String createdBy, KnowledgeStatus status) {
        this.id = UUID.randomUUID();
        this.projectId = projectId;
        this.title = title;
        this.kind = kind;
        this.fileName = fileName;
        this.content = content;
        this.sizeChars = content.length();
        this.createdBy = createdBy;
        this.status = status != null ? status : KnowledgeStatus.ACCEPTED;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public String getTitle() { return title; }
    public KnowledgeKind getKind() { return kind; }
    public KnowledgeStatus getStatus() { return status; }
    public String getFileName() { return fileName; }
    public String getContent() { return content; }
    public int getSizeChars() { return sizeChars; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }

    public void accept() {
        this.status = KnowledgeStatus.ACCEPTED;
    }

    public void updateContent(String title, String content) {
        if (title != null && !title.isBlank()) {
            this.title = title.trim();
        }
        if (content != null) {
            this.content = content.trim();
            this.sizeChars = this.content.length();
        }
    }

    /** Herkunft einer gemergten Spec oder eines Vorschlags: Ticket, Spec-Version, Release, Merge Request und Commit. */
    public void attachOrigin(UUID workItemId, UUID specVersionId, UUID releaseId,
                             String mergeRequest, String commitSha) {
        this.originWorkItemId = workItemId;
        this.originSpecVersionId = specVersionId;
        this.originReleaseId = releaseId;
        this.originMergeRequest = mergeRequest;
        this.originCommitSha = commitSha;
    }

    public void attachRetroOrigin(UUID retroId) { this.originRetroId = retroId; }
    public UUID getOriginRetroId() { return originRetroId; }
    public UUID getOriginWorkItemId() { return originWorkItemId; }
    public UUID getOriginSpecVersionId() { return originSpecVersionId; }
    public UUID getOriginReleaseId() { return originReleaseId; }
    public String getOriginMergeRequest() { return originMergeRequest; }
    public String getOriginCommitSha() { return originCommitSha; }
}
