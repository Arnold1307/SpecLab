package de.acme.speclab.workflow.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.shared.events.SpecSubmitted;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowTemplate;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

// Flag OFF: workflow.auto-approve=false is explicitly set here.
@SpringBootTest(properties = "workflow.auto-approve=false")
@Import(TestcontainersConfig.class)
class WorkflowEventListenerFlagOffTest {

    private static final String DEFINITION = """
        {"id":"event-flag-off","name":"Event flag off","version":"1.0","description":"",
         "stages":[
           {"id":"draft","name":"Draft","approvers":[],"autoTransitionOn":["SpecSubmitted"]},
           {"id":"proposal","name":"Proposal","approvers":[],"autoTransitionOn":[]}]}
        """;

    @Autowired WorkflowInstanceRepository instances;
    @Autowired WorkflowEventRepository events;
    @Autowired WorkflowTemplateRepository templates;
    @Autowired WorkItemRepository workItems;
    @Autowired ApplicationEventPublisher publisher;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void shouldNotAutoTransitionWhenFlagIsOff() {
        var instance = newInstance();

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                publisher.publishEvent(new SpecSubmitted(instance.getWorkItemId(), UUID.randomUUID())));

        assertThat(instances.findById(instance.getId()).orElseThrow().getCurrentStage()).isEqualTo("draft");
        assertThat(events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instance.getId())).isEmpty();
    }

    private WorkflowInstance newInstance() {
        String key = "flagoff-" + UUID.randomUUID();
        var template = templates.save(new WorkflowTemplate(null, key, "Event flag off", "1.0",
                DEFINITION, Instant.now(), Instant.now()));
        var workItem = workItems.save(WorkItem.fromTicket(key.substring(0, 24).toUpperCase(),
                "Event flag off", "", "FEATURE", "HIGH", "test", "lena")).getId();
        return instances.save(new WorkflowInstance(null, workItem, template.getId(), "draft",
                Instant.now().minusSeconds(60), Instant.now(), Instant.now()));
    }
}
