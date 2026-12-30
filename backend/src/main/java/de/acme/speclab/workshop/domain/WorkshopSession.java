package de.acme.speclab.workshop.domain;

import de.acme.speclab.shared.JsonListConverter;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnTransformer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "workshop_session")
public class WorkshopSession {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "work_item_id") private UUID workItemId;
    private String mode = "FULL";
    @Enumerated(EnumType.STRING) private Step step = Step.UNDERSTAND;
    @Column(name = "question_count") private int questionCount;
    @Convert(converter = JsonListConverter.class)
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "challenge_areas_done", columnDefinition = "jsonb")
    private List<String> challengeAreasDone = new ArrayList<>();
    private String status = "ACTIVE";
    @Column(name = "started_at") private Instant startedAt = Instant.now();
    @Version private long version;

    protected WorkshopSession() {}
    public WorkshopSession(UUID workItemId) { this.workItemId = workItemId; }

    public void countQuestion() { questionCount++; }
    public void markAreaDone(ChallengeArea a) {
        if (a != null && !challengeAreasDone.contains(a.name())) {
            challengeAreasDone = new ArrayList<>(challengeAreasDone);
            challengeAreasDone.add(a.name());
        }
    }
    public void goTo(Step s) { this.step = s; if (s == Step.HANDOVER) status = "COMPLETED"; else status = "ACTIVE"; }

    public UUID getId() { return id; }
    public UUID getWorkItemId() { return workItemId; }
    public Step getStep() { return step; }
    public int getQuestionCount() { return questionCount; }
    public List<String> getChallengeAreasDone() { return List.copyOf(challengeAreasDone); }
}
