package de.acme.speclab.review.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

final class Dtos {
    private Dtos() {}
    record CommentRequest(@Pattern(regexp = "REQUIREMENT|SCENARIO|GENERAL", message = "Unbekannter Bezug.") String anchorType,
                          UUID anchorId,
                          @NotBlank(message = "Bitte einen Kommentar eingeben.") @Size(max = 2000, message = "Höchstens 2000 Zeichen.") String text) {}
    record ApprovalRequest(@Pattern(regexp = "APPROVED|CHANGES_REQUESTED", message = "Unbekannte Entscheidung.") String verdict,
                           @Size(max = 2000, message = "Höchstens 2000 Zeichen.") String comment) {}
}
