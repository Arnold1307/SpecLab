package de.acme.speclab.workshop.domain;

import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "workshop_message")
public class WorkshopMessage {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "session_id") private UUID sessionId;
    @Column(name = "persona_id") private String personaId;
    private int seq;
    @Enumerated(EnumType.STRING) private Step step;
    private String sender;
    private String content;
    @Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb")
    @Column(columnDefinition = "jsonb") private List<String> choices = new ArrayList<>();
    @Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb")
    @Column(columnDefinition = "jsonb") private List<String> sources = new ArrayList<>();
    @Column(name = "model_provider") private String modelProvider;
    @Column(name = "model_name") private String modelName;
    public void recordModel(de.acme.speclab.ai.ModelRef model) {
        modelProvider = model.provider(); modelName = model.model();
    }
    public de.acme.speclab.ai.ModelRef getModelRef() {
        return modelProvider == null ? null : new de.acme.speclab.ai.ModelRef(modelProvider, modelName);
    }
    private boolean answered;
    @Column(name = "recommended_answer") private String recommendedAnswer;
    @Column(name = "created_at") private Instant createdAt = Instant.now();

    protected WorkshopMessage() {}

    public static WorkshopMessage ai(UUID sessionId, int seq, Step step, String question, List<String> choices,
                                     List<String> sources, String recommendedAnswer) {
        WorkshopMessage m = new WorkshopMessage();
        m.sessionId = sessionId; m.seq = seq; m.step = step; m.sender = "AI";
        m.content = question; m.choices = choices; m.sources = sources; m.recommendedAnswer = recommendedAnswer;
        return m;
    }

    public static WorkshopMessage user(UUID sessionId, int seq, Step step, String personaId, String text) {
        WorkshopMessage m = new WorkshopMessage();
        m.sessionId = sessionId; m.seq = seq; m.step = step; m.sender = "USER";
        m.personaId = personaId; m.content = text; m.answered = true;
        return m;
    }

    public UUID getId() { return id; }
    public int getSeq() { return seq; }
    public Step getStep() { return step; }
    public String getSender() { return sender; }
    public String getContent() { return content; }
    public String getPersonaId() { return personaId; }
    public List<String> getChoices() { return choices; }
    public List<String> getSources() { return sources; }
    public boolean isAnswered() { return answered; }
    public String getRecommendedAnswer() { return recommendedAnswer; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isAi() { return "AI".equals(sender); }
}
