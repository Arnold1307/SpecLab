package de.acme.speclab.workflow.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

class WorkflowTimeoutJobTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(WorkflowTimeoutJob.class)
            .withBean(WorkflowTimeoutService.class, () -> mock(WorkflowTimeoutService.class));

    @Test
    void jobIsNotRegisteredWhileWorkflowIsDisabled() {
        runner.run(context -> assertThat(context).doesNotHaveBean(WorkflowTimeoutJob.class));
    }

    @Test
    void jobIsRegisteredWhenWorkflowIsEnabled() {
        runner.withPropertyValues("workflow.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(WorkflowTimeoutJob.class));
    }

    @Test
    void tickDelegatesToTimeoutService() {
        var service = mock(WorkflowTimeoutService.class);

        new WorkflowTimeoutJob(service).tick();

        verify(service).checkTimeouts();
    }

    @Test
    void schedulingIsEnabledOnTheMainApplicationClassNotOnTheJob() {
        assertThat(de.acme.speclab.SpeclabApplication.class.isAnnotationPresent(EnableScheduling.class)).isTrue();
        assertThat(WorkflowTimeoutJob.class.isAnnotationPresent(EnableScheduling.class)).isFalse();
    }

    @Test
    void tickRunsOnTheHour() throws NoSuchMethodException {
        Scheduled scheduled = WorkflowTimeoutJob.class.getDeclaredMethod("tick").getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("0 0 * * * *");
    }
}
