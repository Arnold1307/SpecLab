package de.acme.speclab.review.application;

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

    public ReviewService(ApprovalRepository approvals, ReviewCommentRepository comments, ApprovalPolicy policy,
                         Specs specs, Personas personas, ApplicationEventPublisher events) {
        this.approvals = approvals; this.comments = comments; this.policy = policy;
        this.specs = specs; this.personas = personas; this.events = events;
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

    public ReviewView resolve(UUID commentId, PersonaView who) {
        ReviewComment c = comments.findById(commentId).orElseThrow(() -> new NotFoundException("Diesen Kommentar gibt es nicht."));
        c.resolve();
        return review(c.getSpecVersionId());
    }

    public ReviewView decide(UUID vid, String verdict, String comment, PersonaView who) {
        if (who.role() != Role.RE && who.role() != Role.DEV) throw new DomainRuleViolation("Freigeben können nur RE und Dev.");
        SpecSummary spec = specs.summary(vid);
        if (!"IN_REVIEW".equals(spec.status()) || spec.changesRequested())
            throw new DomainRuleViolation("Diese Version ist nicht mehr in der Freigabe.");
        if (approvals.existsBySpecVersionIdAndPersonaId(vid, who.id()))
            throw new DomainRuleViolation("Du hast für diese Version bereits abgestimmt.");
        boolean changes = "CHANGES_REQUESTED".equals(verdict);
        if (changes && (comment == null || comment.isBlank()))
            throw new DomainRuleViolation("Bitte kurz beschreiben, was geändert werden soll.");
        approvals.saveAndFlush(changes ? Approval.requestChanges(vid, who.id(), who.role(), comment.trim())
                                       : Approval.approve(vid, who.id(), who.role(), comment));
        switch (policy.outcome(approvals.findBySpecVersionIdOrderByAtAsc(vid))) {
            case CHANGES_REQUESTED -> events.publishEvent(new ChangesRequested(spec.workItemId(), vid, who.id(), comment.trim()));
            case APPROVED -> events.publishEvent(new SpecApproved(spec.workItemId(), vid));
            case PENDING -> { }
        }
        return review(vid);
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

    private ApprovalView view(Approval a) {
        String name = personas.find(a.getPersonaId()).map(PersonaView::name).orElse(a.getPersonaId());
        return new ApprovalView(a.getPersonaId(), name, a.getRole().name(), a.getVerdict(), a.getComment(), a.getAt());
    }

    private ReviewView.CommentView view(ReviewComment c) {
        String name = personas.find(c.getPersonaId()).map(PersonaView::name).orElse(c.getPersonaId());
        return new ReviewView.CommentView(c.getId(), c.getAnchorType(), c.getAnchorId(), c.getPersonaId(), name,
                c.getText(), c.isResolved(), c.getCreatedAt());
    }
}
