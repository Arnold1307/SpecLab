package de.acme.speclab.spec.application;

import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Problem;
import de.acme.speclab.spec.application.FactorySpecValidator.Unavailable;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import de.acme.speclab.spec.application.FactorySpecValidator.ValidationOutcome;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Calls Pontix's deterministic validator, keeping Pontix as the canonical factory-spec/v1 rule set. */
final class PontixFactorySpecValidator implements FactorySpecValidator {

    private static final String FORMAT = "factory-spec/v1";
    private static final String VALIDATE_PATH = "/api/jira/superpowers/factory-spec/validate";
    private static final String CSRF_PRIME_PATH = "/api/auth/me";

    private final RestClient client;

    PontixFactorySpecValidator(PontixFactorySpecValidatorProperties properties, RestClient.Builder builder) {
        this.client = builder.baseUrl(properties.baseUrl().toString())
                .defaultHeaders(headers -> headers.setBasicAuth(properties.username(), properties.password()))
                .build();
    }

    @Override
    public ValidationOutcome validate(String markdown) {
        try {
            var prime = client.get().uri(CSRF_PRIME_PATH).retrieve().toBodilessEntity();
            String csrf = prime.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                    .filter(cookie -> cookie.startsWith("XSRF-TOKEN="))
                    .map(PontixFactorySpecValidator::cookieValue)
                    .findFirst().orElse(null);
            if (csrf == null || csrf.isBlank()) return new Unavailable("Pontix hat kein CSRF-Token geliefert.");

            ValidationResponse response = client.post().uri(VALIDATE_PATH)
                    .cookie("XSRF-TOKEN", csrf)
                    .header("X-XSRF-TOKEN", csrf)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ValidationRequest(markdown))
                    .retrieve().body(ValidationResponse.class);
            if (response == null || !FORMAT.equals(response.format()) || response.valid() == null
                    || response.errors() == null) {
                return new Unavailable("Pontix hat eine unvollständige Validator-Antwort geliefert.");
            }
            if (response.valid()) return new Valid();
            return new Invalid(response.errors().stream().map(error -> new Problem("/", error)).toList());
        } catch (RestClientResponseException ex) {
            return new Unavailable("Pontix-Validator antwortet mit HTTP " + ex.getStatusCode().value() + ".");
        } catch (ResourceAccessException ex) {
            return new Unavailable("Pontix-Validator ist nicht erreichbar.");
        }
    }

    private static String cookieValue(String setCookie) {
        int start = "XSRF-TOKEN=".length();
        int end = setCookie.indexOf(';', start);
        return end < 0 ? setCookie.substring(start) : setCookie.substring(start, end);
    }

    private record ValidationRequest(String markdown) {}
    private record ValidationResponse(String format, Boolean valid, List<String> errors) {}
}
