package de.acme.speclab.review.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.review.application.ReviewService;
import de.acme.speclab.review.application.ReviewView;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
class ReviewController {
    private final ReviewService reviews;
    private final CurrentPersona persona;

    ReviewController(ReviewService reviews, CurrentPersona persona) {
        this.reviews = reviews;
        this.persona = persona;
    }

    @GetMapping("/api/specs/{vid}/review")
    ReviewView review(@PathVariable UUID vid) {
        return reviews.review(vid);
    }

    @PostMapping("/api/specs/{vid}/comments")
    ReviewView comment(@PathVariable UUID vid, @Valid @RequestBody Dtos.CommentRequest r) {
        return reviews.comment(vid, r.anchorType() == null ? "GENERAL" : r.anchorType(), r.anchorId(), r.text(), persona.get());
    }

    @PatchMapping("/api/comments/{id}/resolve")
    ReviewView resolve(@PathVariable UUID id) {
        return reviews.resolve(id, persona.get());
    }

    @PostMapping("/api/specs/{vid}/approvals")
    ReviewView decide(@PathVariable UUID vid, @Valid @RequestBody Dtos.ApprovalRequest r) {
        return reviews.decide(vid, r.verdict(), r.comment(), persona.get());
    }
}
