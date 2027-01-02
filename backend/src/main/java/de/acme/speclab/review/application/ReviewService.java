package de.acme.speclab.review.application;

import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.review.ApprovalView;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.review.domain.Approval;
import de.acme.speclab.review.domain.ReviewComment;
import de.acme.speclab.review.infrastructure.ApprovalRepository;
import de.acme.speclab.review.infrastructure.ReviewCommentRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class ReviewService implements Reviews {
    private final ApprovalRepository approvals;
    private final ReviewCommentRepository comments;
    private final ApprovalPolicy policy;
    private final Specs specs;
    private final Personas personas;
    private final ApplicationEventPublisher events;
    // Stufe 2 (Task 2): optionaler Audit-Mitschnitt in die neue gate1_approval-Tabelle. Über
    // Optional<Gate1Approvals> statt @Autowired(required = false) auf einem Feld, weil Spring
    // Modulith Feld-Injection global verbietet ("Prefer constructor injection instead!") – bleibt
    // aber genauso optional: review funktioniert unverändert, auch ganz ohne approval-Modul.
    // Siehe task-2-brief.md, Abschnitt "ReviewService Integration": approval bleibt reine
    // Audit-Ablage, review bleibt alleinige Quelle der Stage-Übergänge.
    private final Optional<Gate1Approvals> gate1Approvals;

    public ReviewService(ApprovalRepository approvals, ReviewCommentRepository comments, ApprovalPolicy policy,
                         Specs specs, Personas personas, ApplicationEventPublisher events,
                         Optional<Gate1Approvals> gate1Approvals) {
        this.approvals = approvals; this.comments = comments; this.policy = policy;
        this.specs = specs; this.personas = personas; this.events = events;
        this.gate1Approvals = gate1Approvals;
    }

    @Transactional(readOnly = true)
    public ReviewView review(UUID vid) {
        SpecSummary spec = specs.summary(vid);
        List<Approval> list = approvals.findBySpecVersionIdOrderByAtAsc(vid);
        return new ReviewView(vid, spec.status(), list.stream().map(this::view).toList(),
                policy.missingRoles(list).stream().map(Enum::name).toList(),
                comments.findBySpecVersionIdOrderByCreatedAtAsc(vid).stream().map(this::view).toList(),
                previousRequest(spec).orElse(null));
    }

    public ReviewView comment(UUID vid, String anchorType, UUID anchorId, String text, PersonaView who) {
        if (!"IN_REVIEW".equals(specs.summary(vid).status()))
            throw new DomainRuleViolation("Kommentare sind nur während der Freigabe möglich.");
        comments.save(new ReviewComment(vid, who.id(), anchorType, anchorId, text.trim()));
        return review(vid);
    }

    /** Spec-Version eines Kommentars, für die Zugriffsprüfung vor einer Änderung. */
    @Transactional(readOnly = true)
    public UUID specVersionOf(UUID commentId) {
        return comments.findById(commentId).map(ReviewComment::getSpecVersionId)
                .orElseThrow(() -> new NotFoundException("Diesen Kommentar gibt es nicht."));
    }

    public ReviewView resolve(UUID commentId, PersonaView who) {
        ReviewComment c = comments.findById(commentId).orElseThrow(() -> new NotFoundException("Diesen Kommentar gibt es nicht."));
        c.resolve();
        return review(c.getSpecVersionId());
    }

    public ReviewView decide(UUID vid, String verdict, String comment, PersonaView who) {
        if (who.role() != Role.REVIEWER && who.role() != Role.PO) throw new DomainRuleViolation("Freigeben können nur Reviewer und PO.");
        SpecSummary spec = specs.summary(vid);
        if (who.id().equals(spec.createdBy())) {
            throw new DomainRuleViolation("Die Autorin oder der Autor darf die eigene Spec nicht freigeben.");
        }
        if (!"IN_REVIEW".equals(spec.status()) || spec.changesRequested())
            throw new DomainRuleViolation("Diese Version ist nicht mehr in der Freigabe.");
        if (approvals.existsBySpecVersionIdAndPersonaId(vid, who.id()))
            throw new DomainRuleViolation("Du hast für diese Version bereits abgestimmt.");
        boolean changes = "CHANGES_REQUESTED".equals(verdict);
        if (changes && (comment == null || comment.isBlank()))
            throw new DomainRuleViolation("Bitte kurz beschreiben, was geändert werden soll.");
        String trimmedComment = comment == null ? null : comment.trim();
        approvals.saveAndFlush(changes ? Approval.requestChanges(vid, who.id(), who.role(), trimmedComment)
                                       : Approval.approve(vid, who.id(), who.role(), trimmedComment));
        if (!changes) {
            // Stufe 2: jede einzelne RE/DEV-Freigabe zusätzlich in gate1_approval protokollieren
            // (reine Audit-Ablage, kein erneuter Stage-Wechsel – siehe Gate1Approvals.recordAudit).
            gate1Approvals.ifPresent(g -> g.recordAudit(vid, who.role(), who.id(), trimmedComment));
        }
        switch (policy.outcome(approvals.findBySpecVersionIdOrderByAtAsc(vid))) {
            case CHANGES_REQUESTED -> events.publishEvent(new ChangesRequested(spec.workItemId(), vid, who.id(), trimmedComment));
            case APPROVED -> events.publishEvent(new SpecApproved(spec.workItemId(), vid, who.id()));
            case PENDING -> { }
        }
        return review(vid);
    }

    @EventListener
    void on(ChangesRequested e) {
        if (e.specVersionId() == null) return;
        try {
            specs.summary(e.specVersionId());
        } catch (NotFoundException ignored) {
            return;
        }
        if (!approvals.existsBySpecVersionIdAndPersonaId(e.specVersionId(), e.personaId())) {
            personas.find(e.personaId()).ifPresent(p ->
                    approvals.save(Approval.requestChanges(e.specVersionId(), p.id(), p.role(), e.comment())));
        }
    }

    @Override @Transactional(readOnly = true)
    public List<ApprovalView> approvalsFor(UUID specVersionId) {
        return approvals.findBySpecVersionIdOrderByAtAsc(specVersionId).stream().map(this::view).toList();
    }

    @Override @Transactional(readOnly = true)
    public Optional<ApprovalView> lastChangeRequest(UUID workItemId) {
        List<UUID> ids = specs.versionsOf(workItemId).stream().map(SpecSummary::id).toList();
        if (ids.isEmpty()) return Optional.empty();
        return approvals.findBySpecVersionIdInAndVerdictOrderByAtDesc(ids, "CHANGES_REQUESTED").stream().findFirst().map(this::view);
    }

    private Optional<ApprovalView> previousRequest(SpecSummary spec) {
        if (spec.versionNo() <= 1) return Optional.empty();
        List<UUID> older = specs.versionsOf(spec.workItemId()).stream()
                .filter(s -> s.versionNo() < spec.versionNo()).map(SpecSummary::id).toList();
        return approvals.findBySpecVersionIdInAndVerdictOrderByAtDesc(older, "CHANGES_REQUESTED").stream().findFirst().map(this::view);
    }

    @Override @Transactional(readOnly = true)
    public List<de.acme.speclab.review.ReviewCommentView> commentsFor(UUID specVersionId) {
        return comments.findBySpecVersionIdOrderByCreatedAtAsc(specVersionId).stream()
                .map(c -> new de.acme.speclab.review.ReviewCommentView(c.getId(), c.getSpecVersionId(), c.getPersonaId(),
                        c.getText(), c.isResolved(), c.getCreatedAt())).toList();
    }

    private ApprovalView view(Approval a) {
        String name = personas.find(a.getPersonaId()).map(PersonaView::name).orElse(a.getPersonaId());
        return new ApprovalView(a.getId(), a.getPersonaId(), name, a.getRole().name(), a.getVerdict(), a.getComment(), a.getAt());
    }

    private ReviewView.CommentView view(ReviewComment c) {
        String name = personas.find(c.getPersonaId()).map(PersonaView::name).orElse(c.getPersonaId());
        return new ReviewView.CommentView(c.getId(), c.getAnchorType(), c.getAnchorId(), c.getPersonaId(), name,
                c.getText(), c.isResolved(), c.getCreatedAt());
    }
}
