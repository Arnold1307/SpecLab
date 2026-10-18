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

    protected KnowledgeSource() {}

    public KnowledgeSource(UUID projectId, String title, KnowledgeKind kind, String fileName,
                           String content, String createdBy) {
        this.id = UUID.randomUUID();
        this.projectId = projectId;
        this.title = title;
        this.kind = kind;
        this.fileName = fileName;
        this.content = content;
        this.sizeChars = content.length();
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public String getTitle() { return title; }
    public KnowledgeKind getKind() { return kind; }
    public String getFileName() { return fileName; }
    public String getContent() { return content; }
    public int getSizeChars() { return sizeChars; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
