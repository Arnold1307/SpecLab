package de.acme.speclab.ai.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "llm_call")
public class LlmCall {
    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "work_item_id")
    private UUID workItemId;

    @Column(name = "persona_id")
    private String personaId;

    private String purpose;
    private String provider;
    private String model;

    @Column(name = "tokens_in")
    private Integer tokensIn;

    @Column(name = "tokens_out")
    private Integer tokensOut;

    @Column(name = "latency_ms")
    private int latencyMs;

    private String status;

    @Column(name = "created_at")
    private Instant createdAt = Instant.now();

    protected LlmCall() {}

    public LlmCall(UUID workItemId, String personaId, String purpose, String provider, String model,
                   Integer tokensIn, Integer tokensOut, int latencyMs, String status) {
        this.workItemId = workItemId;
        this.personaId = personaId;
        this.purpose = purpose;
        this.provider = provider;
        this.model = model;
        this.tokensIn = tokensIn;
        this.tokensOut = tokensOut;
        this.latencyMs = latencyMs;
        this.status = status;
    }

    public UUID getId() { return id; }
    public UUID getWorkItemId() { return workItemId; }
    public String getPersonaId() { return personaId; }
    public String getProvider() { return provider; }
    public String getModel() { return model; }
    public Integer getTokensIn() { return tokensIn; }
    public String getStatus() { return status; }
    public Integer getTokensOut() { return tokensOut; }
    public String getPurpose() { return purpose; }
    public Instant getCreatedAt() { return createdAt; }
    public int getLatencyMs() { return latencyMs; }
}
