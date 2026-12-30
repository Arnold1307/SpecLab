package de.acme.speclab.ai;

import de.acme.speclab.shared.DomainRuleViolation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Persisted choice per authenticated persona and phase. Removed choices fail visibly. */
@Service
public class ModelChoices {
    private final JdbcClient db;
    private final ModelCatalog catalog;
    public ModelChoices(JdbcClient db, ModelCatalog catalog) { this.db = db; this.catalog = catalog; }
    public static LlmPurpose phase(LlmPurpose purpose) {
        return switch (purpose) {
            case WORKSHOP_UNDERSTAND, WORKSHOP_CHALLENGE -> LlmPurpose.GRILL;
            case ASK_CODE -> LlmPurpose.ASK;
            default -> purpose;
        };
    }
    public ModelRef selected(String personaId, LlmPurpose purpose) {
        ModelRef ref = db.sql("SELECT provider, model FROM ai_model_choice WHERE persona_id = :p AND purpose = :u")
            .param("p", personaId).param("u", phase(purpose).name())
            .query((rs, n) -> new ModelRef(rs.getString(1), rs.getString(2))).optional()
            .orElseGet(() -> catalog.forPurpose(purpose).stream().findFirst().map(ModelCatalog.Entry::ref)
                .orElseThrow(() -> new DomainRuleViolation("Fuer diese Phase ist kein geeignetes Modell freigegeben.")));
        catalog.requireAllowed(ref, purpose);
        return ref;
    }
    public ModelRef choose(String personaId, LlmPurpose purpose, ModelRef ref) {
        catalog.requireAllowed(ref, purpose);
        db.sql("INSERT INTO ai_model_choice (persona_id, purpose, provider, model) VALUES (:p, :u, :v, :m) "
            + "ON CONFLICT (persona_id, purpose) DO UPDATE SET provider = :v, model = :m")
            .param("p", personaId).param("u", phase(purpose).name()).param("v", ref.provider()).param("m", ref.model()).update();
        return ref;
    }
    public LlmRequest resolve(LlmRequest request) {
        ModelRef ref = request.modelRef() == null ? selected(request.personaId(), request.purpose())
            : choose(request.personaId(), request.purpose(), request.modelRef());
        return new LlmRequest(request.purpose(), request.system(), request.user(), request.workItemId(),
            request.personaId(), request.timeout(), request.hints(), ref);
    }
}
