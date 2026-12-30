package de.acme.speclab.integration.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JiraConnectionRuntimeTest {

    @Test
    void changesAreRefusedWhenJiraWasNotEnabledAtStartup() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JiraClient> client = mock(ObjectProvider.class);
        when(client.getIfAvailable()).thenReturn(null);
        JiraConnectionRuntime runtime = new JiraConnectionRuntime(client);

        assertThatThrownBy(() -> runtime.apply("https://example.atlassian.net", "bot@example.com", "t", "PROJ"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Neustart");
    }

    @Test
    void aMalformedBaseUrlIsRejectedBeforeAnythingChanges() {
        @SuppressWarnings("unchecked")
        ObjectProvider<JiraClient> client = mock(ObjectProvider.class);
        when(client.getIfAvailable()).thenReturn(mock(JiraClient.class));
        JiraConnectionRuntime runtime = new JiraConnectionRuntime(client);

        assertThatThrownBy(() -> runtime.apply("not a url", "bot@example.com", "t", "PROJ"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Basis-URL");
    }
}
