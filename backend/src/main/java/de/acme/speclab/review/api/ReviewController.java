package de.acme.speclab.review.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.Specs;
import de.acme.speclab.review.application.ReviewService;
import de.acme.speclab.review.application.ReviewView;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
class ReviewController {
    private final ReviewService reviews;
    private final CurrentPersona persona;
    private final Specs specs;
    private final WorkItemAccess access;

    ReviewController(ReviewService reviews, CurrentPersona persona, Specs specs, WorkItemAccess access) {
        this.specs = specs;
        this.access = access;
        this.reviews = reviews;
        this.persona = persona;
    }

    @GetMapping("/api/specs/{vid}/review")
    ReviewView review(@PathVariable UUID vid) {
        access.read(specs.summary(vid).workItemId());
        return reviews.review(vid);
    }

    @PostMapping("/api/specs/{vid}/comments")
    ReviewView comment(@PathVariable UUID vid, @Valid @RequestBody Dtos.CommentRequest r) {
        access.contribute(specs.summary(vid).workItemId());
        return reviews.comment(vid, r.anchorType() == null ? "GENERAL" : r.anchorType(), r.anchorId(), r.text(), persona.get());
    }

    @PatchMapping("/api/comments/{id}/resolve")
    ReviewView resolve(@PathVariable UUID id) {
        access.contribute(specs.summary(reviews.specVersionOf(id)).workItemId());
        return reviews.resolve(id, persona.get());
    }

    @PostMapping("/api/specs/{vid}/approvals")
    ResponseEntity<ProblemDetail> decide(@PathVariable UUID vid,
                                         @RequestBody(required = false) Dtos.ApprovalRequest r) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                HttpStatus.GONE,
                "Dieser Freigabe-Endpunkt wurde abgelöst. Bitte /api/features/{featureId}/workflow/approve verwenden.");
        pd.setTitle("Endpoint abgelöst");
        return ResponseEntity.status(HttpStatus.GONE).body(pd);
    }
}
