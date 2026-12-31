package de.acme.speclab.spec.infrastructure;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** WS-25 AK-4: sdlcEvents ist DOWN mit dem Namen der fehlenden Einstellung, sonst UP. */
class SpecEventHealthIndicatorTest {

    @Test
    void downWithMissingSettingNamesWhenUnconfigured() {
        SpecEventOutbox outbox = mock(SpecEventOutbox.class);
        when(outbox.configured()).thenReturn(false);
        when(outbox.missingSettings()).thenReturn("COMPANY_MCP_EVENTS_URL COMPANY_MCP_SERVICE_TOKEN");
        when(outbox.countByStatus()).thenReturn(Map.of("PENDING", 2L));

        var health = new SpecEventHealthIndicator(outbox).health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsEntry("missing", "COMPANY_MCP_EVENTS_URL COMPANY_MCP_SERVICE_TOKEN");
        assertThat(health.getDetails()).containsEntry("PENDING", 2L);
    }

    @Test
    void upWhenConfigured() {
        SpecEventOutbox outbox = mock(SpecEventOutbox.class);
        when(outbox.configured()).thenReturn(true);
        when(outbox.countByStatus()).thenReturn(Map.of());

        var health = new SpecEventHealthIndicator(outbox).health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).doesNotContainKey("missing");
    }
}
