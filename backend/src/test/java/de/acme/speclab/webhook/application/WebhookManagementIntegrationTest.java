package de.acme.speclab.webhook.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.DomainRuleViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {
        "speclab.secret-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "speclab.webhooks.allow-http=true",
        "speclab.webhooks.allow-private-targets=true"
})
class WebhookManagementIntegrationTest {

    @Autowired WebhookSubscriptions subscriptions;
    @Autowired JdbcTemplate jdbc;

    @Test void createReturnsSecretOnceAndListingNeverShowsIt() {
        WebhookSubscriptions.Created created = subscriptions.create("mgmt-secret",
                "http://127.0.0.1:9/hook", List.of("spec.approved", "spec.approved", "stage.changed"), "admin");
        try {
            assertThat(created.secret()).startsWith("whsec_").hasSizeGreaterThan(40);
            assertThat(created.subscription().eventTypes()).containsExactly("spec.approved", "stage.changed");
            assertThat(created.subscription().createdBy()).isEqualTo("admin");

            String stored = jdbc.queryForObject("SELECT secret_enc FROM webhook_subscription WHERE id = ?",
                    String.class, created.subscription().id());
            assertThat(stored).doesNotContain(created.secret());

            assertThat(subscriptions.list()).anySatisfy(v -> assertThat(v.id()).isEqualTo(created.subscription().id()));
        } finally {
            subscriptions.delete(created.subscription().id());
        }
    }

    @Test void disableAndDeleteAndUnknownIds() {
        WebhookSubscriptions.Created created = subscriptions.create("mgmt-toggle",
                "http://127.0.0.1:9/hook", List.of("spec.approved"), "admin");
        UUID id = created.subscription().id();

        assertThat(subscriptions.setEnabled(id, false).enabled()).isFalse();
        assertThat(subscriptions.deliveries(id)).isEmpty();
        subscriptions.delete(id);

        assertThatThrownBy(() -> subscriptions.delete(id)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> subscriptions.setEnabled(id, true)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> subscriptions.deliveries(id)).isInstanceOf(NotFoundException.class);
    }

    @Test void invalidInputIsRejectedBeforeAnythingIsStored() {
        assertThatThrownBy(() -> subscriptions.create("", "http://127.0.0.1:9/hook", List.of("spec.approved"), "a"))
                .isInstanceOf(DomainRuleViolation.class);
        assertThatThrownBy(() -> subscriptions.create("x", "http://127.0.0.1:9/hook", List.of(), "a"))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("Ereignistyp");
        assertThatThrownBy(() -> subscriptions.create("x", "http://127.0.0.1:9/hook", List.of("nope"), "a"))
                .isInstanceOf(DomainRuleViolation.class).hasMessageContaining("nope");
    }
}
