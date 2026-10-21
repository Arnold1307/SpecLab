package de.acme.speclab.feature.domain;

import de.acme.speclab.feature.TransitionView;
import de.acme.speclab.shared.Stage;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stage_transition")
public class StageTransition {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "work_item_id") private UUID workItemId;
    @Column(name = "persona_id") private String personaId;
    @Enumerated(EnumType.STRING) @Column(name = "from_stage") private Stage fromStage;
    @Enumerated(EnumType.STRING) @Column(name = "to_stage") private Stage toStage;
    private String reason;
    private Instant at = Instant.now();

    protected StageTransition() {}
    public StageTransition(UUID workItemId, String personaId, Stage from, Stage to, String reason) {
        this.workItemId = workItemId; this.personaId = personaId; this.fromStage = from; this.toStage = to; this.reason = reason;
    }
    public TransitionView view() { return new TransitionView(id, fromStage, toStage, personaId, reason, at); }
}
