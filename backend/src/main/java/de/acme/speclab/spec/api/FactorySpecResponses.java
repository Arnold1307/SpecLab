package de.acme.speclab.spec.api;

import de.acme.speclab.spec.application.FactorySpecExportService.Delivered;
import de.acme.speclab.spec.application.FactorySpecExportService.NotConfigured;
import de.acme.speclab.spec.application.FactorySpecExportService.Rejected;
import de.acme.speclab.spec.application.FactorySpecExportService.Result;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/** HTTP-Antwort für das Übergabepaket factory-spec/v1; Token- und Sitzungs-Endpunkt nutzen dieselbe Abbildung. */
final class FactorySpecResponses {

    private FactorySpecResponses() {}

    static ResponseEntity<?> of(UUID vid, Result result) {
        return switch (result) {
            case Delivered d -> ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"spec-" + vid + ".factory-spec.md\"")
                    .header("X-Factory-Spec-Hash", d.sha256())
                    .body(d.markdown());
            case Rejected r -> problem(HttpStatus.UNPROCESSABLE_ENTITY, "Paket ungültig",
                    "Der Validator hat das Paket abgelehnt.", "errors", r.errors());
            case NotConfigured n -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Validator nicht eingerichtet",
                    n.reason(), null, null);
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail,
                                                         String property, List<?> value) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        if (property != null) pd.setProperty(property, value);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
