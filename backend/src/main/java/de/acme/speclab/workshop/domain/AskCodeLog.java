package de.acme.speclab.workshop.domain;

import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "ask_code_log")
public class AskCodeLog {
    @Id private UUID id;
    @Column(name = "spec_version_id")
    private UUID specVersionId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "persona_id")
    private Persona persona;
    private String question;
    private String answer;
    @Convert(converter = JsonListConverter.class)
    @ColumnTransformer(write = "?::jsonb")
    @Column(columnDefinition = "jsonb")
    private List<String> sources = new ArrayList<>();
    @Column(name = "ai_model")
    private String aiModel;
    @Column(name = "duration_ms")
    private Integer durationMs;
    @Column(name = "queried_at")
    private LocalDateTime queriedAt;

    protected AskCodeLog() {}

    public AskCodeLog(UUID specVersionId, Persona persona, String question, String answer,
                      List<String> sources, String aiModel, int durationMs) {
        this.id = UUID.randomUUID();
        this.specVersionId = specVersionId;
        this.persona = persona;
        this.question = question;
        this.answer = answer;
        this.sources = sources == null ? List.of() : new ArrayList<>(sources);
        this.aiModel = aiModel;
        this.durationMs = durationMs;
        this.queriedAt = LocalDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getSpecVersionId() { return specVersionId; }
    public Persona getPersona() { return persona; }
    public String getQuestion() { return question; }
    public String getAnswer() { return answer; }
    public List<String> getSources() { return sources; }
    public String getAiModel() { return aiModel; }
    public Integer getDurationMs() { return durationMs; }
    public LocalDateTime getQueriedAt() { return queriedAt; }
}
