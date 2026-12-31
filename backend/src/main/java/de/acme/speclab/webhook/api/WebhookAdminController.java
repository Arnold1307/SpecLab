package de.acme.speclab.webhook.api;

import de.acme.speclab.webhook.application.WebhookSubscriptions;
import de.acme.speclab.webhook.application.WebhookSubscriptions.Created;
import de.acme.speclab.webhook.application.WebhookSubscriptions.DeliveryView;
import de.acme.speclab.webhook.application.WebhookSubscriptions.SubscriptionView;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Webhook-Verwaltung. Pfad unter {@code /api/admin/**}: nur ROLE_ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/admin/webhooks")
public class WebhookAdminController {

    public record CreateRequest(String name, String url, List<String> eventTypes) {}
    public record EnabledRequest(boolean enabled) {}
    /** Das Geheimnis erscheint nur in dieser Antwort; danach ist es nicht mehr abrufbar. */
    public record CreatedResponse(SubscriptionView subscription, String secret) {}

    private final WebhookSubscriptions subscriptions;

    public WebhookAdminController(WebhookSubscriptions subscriptions) {
        this.subscriptions = subscriptions;
    }

    @GetMapping
    public List<SubscriptionView> list() {
        return subscriptions.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedResponse create(@RequestBody CreateRequest body, Authentication auth) {
        Created created = subscriptions.create(body.name(), body.url(), body.eventTypes(), auth.getName());
        return new CreatedResponse(created.subscription(), created.secret());
    }

    @PatchMapping("/{id}")
    public SubscriptionView setEnabled(@PathVariable UUID id, @RequestBody EnabledRequest body) {
        return subscriptions.setEnabled(id, body.enabled());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        subscriptions.delete(id);
    }

    @GetMapping("/{id}/deliveries")
    public List<DeliveryView> deliveries(@PathVariable UUID id) {
        return subscriptions.deliveries(id);
    }
}
