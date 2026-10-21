package de.acme.speclab.integration.infrastructure;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

// Only the local adapter's condition and the JiraProperties checks are testable here. JiraTicketSystem
// arrives in Task 3, so the "enabled" side of the switch is asserted there.
class JiraProfileSwitchTest {

    private static final String[] JIRA_SETTINGS = {
        "speclab.jira.base-url=https://example.atlassian.net",
        "speclab.jira.email=bot@example.com",
        "speclab.jira.project-key=PROJ"
    };

    private static ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
            .withUserConfiguration(JiraIntegrationConfig.class, LocalTicketAdapter.class)
            .withBean(JdbcClient.class, () -> Mockito.mock(JdbcClient.class))
            .withBean(de.acme.speclab.integration.LocalTickets.class, () -> Mockito.mock(de.acme.speclab.integration.LocalTickets.class))
            .withBean(RestClient.Builder.class, RestClient::builder);
    }

    @Test
    void localAdapterIsActiveWhenJiraIsNotConfigured() {
        runner().run((AssertableApplicationContext ctx) -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).hasSingleBean(LocalTicketAdapter.class);
        });
    }

    @Test
    void localAdapterStepsAsideWhenJiraIsEnabled() {
        runner()
            .withPropertyValues(JIRA_SETTINGS)
            .withPropertyValues("speclab.jira.enabled=true", "speclab.jira.api-token=test-token")
            .run(ctx -> {
                assertThat(ctx).hasNotFailed();
                assertThat(ctx).doesNotHaveBean(LocalTicketAdapter.class);
            });
    }

    @Test
    void enabledJiraWithoutTokenFailsWithReadableMessage() {
        runner()
            .withPropertyValues(JIRA_SETTINGS)
            .withPropertyValues("speclab.jira.enabled=true")
            .run(ctx -> {
                assertThat(ctx).hasFailed();
                assertThat(rootCause(ctx.getStartupFailure()).getMessage()).contains("SPECLAB_JIRA_API_TOKEN");
            });
    }

    @Test
    void invalidProjectKeyIsRejectedWhenEnabled() {
        runner()
            .withPropertyValues(JIRA_SETTINGS)
            .withPropertyValues("speclab.jira.enabled=true", "speclab.jira.api-token=test-token",
                "speclab.jira.project-key=proj-1")
            .run(ctx -> {
                assertThat(ctx).hasFailed();
                assertThat(rootCause(ctx.getStartupFailure()).getMessage()).contains("SPECLAB_JIRA_PROJECT_KEY");
            });
    }

    @Test
    void settingsNeverPrintTheApiToken() {
        var props = new JiraProperties(true, java.net.URI.create("https://example.atlassian.net"), "bot@example.com",
            "super-secret-token", "PROJ", null, null);

        assertThat(props.toString()).doesNotContain("super-secret-token").contains("PROJ");
    }

    @Test
    void enabledJiraStartsWithoutAnyRestClientBuilderBean() {
        // Regression guard: the client must build its own RestClient, or an enabled Jira link cannot start.
        new ApplicationContextRunner()
            .withUserConfiguration(JiraIntegrationConfig.class)
            .withPropertyValues(JIRA_SETTINGS)
            .withPropertyValues("speclab.jira.enabled=true", "speclab.jira.api-token=test-token")
            .run(ctx -> {
                assertThat(ctx).hasNotFailed();
                assertThat(ctx).hasSingleBean(JiraClient.class);
            });
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null) t = t.getCause();
        return t;
    }
}
