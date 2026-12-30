package de.acme.speclab.integration.api;

import de.acme.speclab.integration.infrastructure.JiraProperties;
import de.acme.speclab.integration.infrastructure.JiraSyncStateRepository;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Shows whether the Jira link is working. Never returns the token or the Jira base URL. */
@RestController
@RequestMapping("/api/integrations/jira")
public class JiraStatusController {

    public record JiraStatusView(boolean enabled, Instant lastSuccessAt, Instant lastErrorAt,
                                 String lastError, int consecutiveFailures, Instant nextAttemptAt) {}

    private final JiraProperties props;
    private final JiraSyncStateRepository syncState;

    public JiraStatusController(JiraProperties props, JiraSyncStateRepository syncState) {
        this.props = props;
        this.syncState = syncState;
    }

    @GetMapping("/status")
    public JiraStatusView status() {
        if (!props.enabled()) {
            return new JiraStatusView(false, null, null, null, 0, null);
        }
        JiraSyncStateRepository.State s = syncState.read();
        return new JiraStatusView(true, s.lastSuccessAt(), s.lastErrorAt(), s.lastError(),
            s.consecutiveFailures(), s.nextAttemptAt());
    }
}
