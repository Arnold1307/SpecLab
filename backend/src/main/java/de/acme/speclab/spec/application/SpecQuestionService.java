package de.acme.speclab.spec.application;

import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.spec.domain.SpecQuestion;
import de.acme.speclab.spec.domain.SpecQuestionStatus;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecQuestionRepository;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class SpecQuestionService {
    private static final int MAX_LENGTH = 2000;

    private final SpecVersionRepository versions;
    private final SpecQuestionRepository questions;

    public SpecQuestionService(SpecVersionRepository versions, SpecQuestionRepository questions) {
        this.versions = versions; this.questions = questions;
    }

    /** Die Entwicklung stellt eine Rückfrage zur aktuellen, freigegebenen Version. Die Version bleibt unverändert. */
    public SpecQuestionView ask(UUID vid, String text, PersonaView who) {
        SpecVersion v = version(vid);
        SpecVersion latest = versions.findTopByWorkItemIdOrderByVersionNoDesc(v.getWorkItemId()).orElseThrow();
        if (!latest.getId().equals(vid)) throw new DomainRuleViolation("Rückfragen gibt es nur zur aktuellen Version.");
        if (v.getStatus() != SpecStatus.APPROVED) throw new DomainRuleViolation("Rückfragen gibt es nur zu freigegebenen Versionen.");
        if (who.role() != Role.DEV) throw new DomainRuleViolation("Rückfragen stellt die Entwicklung.");
        SpecQuestion q = questions.save(new SpecQuestion(vid, checkedText(text), who.id()));
        return view(q);
    }

    /** PO und BA beantworten offene Rückfragen. */
    public SpecQuestionView answer(UUID qid, String answer, PersonaView who) {
        SpecQuestion q = questions.findById(qid).orElseThrow(() -> new NotFoundException("Diese Rückfrage gibt es nicht."));
        if (who.role() != Role.PO && who.role() != Role.BA) throw new DomainRuleViolation("Rückfragen beantworten PO oder BA.");
        if (q.getStatus() != SpecQuestionStatus.OPEN) throw new DomainRuleViolation("Diese Rückfrage ist schon beantwortet.");
        q.answer(checkedText(answer), who.id());
        return view(q);
    }

    @Transactional(readOnly = true)
    public List<SpecQuestionView> listFor(UUID vid) {
        return questions.findBySpecVersionIdOrderByCreatedAtAsc(vid).stream().map(SpecQuestionService::view).toList();
    }

    /** Feature einer Spec-Version, für die Zugriffsprüfung. */
    @Transactional(readOnly = true)
    public UUID workItemOf(UUID vid) { return version(vid).getWorkItemId(); }

    /** Feature einer Rückfrage, für die Zugriffsprüfung. */
    @Transactional(readOnly = true)
    public UUID workItemOfQuestion(UUID qid) {
        return questions.findById(qid).map(q -> workItemOf(q.getSpecVersionId()))
                .orElseThrow(() -> new NotFoundException("Diese Rückfrage gibt es nicht."));
    }

    private SpecVersion version(UUID vid) {
        return versions.findById(vid).orElseThrow(() -> new NotFoundException("Diese Spec-Version gibt es nicht."));
    }

    private static String checkedText(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty() || t.length() > MAX_LENGTH) throw new DomainRuleViolation("Der Text braucht zwischen 1 und 2000 Zeichen.");
        return t;
    }

    private static SpecQuestionView view(SpecQuestion q) {
        return new SpecQuestionView(q.getId(), q.getSpecVersionId(), q.getText(), q.getAskedBy(), q.getStatus().name(),
                q.getAnswer(), q.getAnsweredBy());
    }
}
