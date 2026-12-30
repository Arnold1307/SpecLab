package de.acme.speclab.overview;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.acceptance.application.AcceptanceService;
import de.acme.speclab.approval.application.ApprovalService;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.overview.application.InboxService;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class InboxServiceTest {
    @Autowired InboxService inbox;
    @Autowired WorkItemRepository workItems;
    @Autowired SpecVersionRepository specs;
    @Autowired PersonaRepository personas;
    @Autowired StageService stages;
    @Autowired ApprovalService approvals;
    @Autowired AcceptanceService acceptances;

    @Test
    void showsGate1ApprovalUntilPersonaApproves() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-970", "Inbox Gate 1", "Test", "FEATURE", "HIGH", "inbox-g1", "lena"));
        stages.systemMove(item.getId(), Stage.APPROVAL, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        var before = inbox.getInboxFor(re);
        assertThat(before).anyMatch(i -> i.key().equals("PROJ-970") && i.taskType().equals("GATE_1_APPROVAL"));

        approvals.recordApproval(spec, Role.RE, re, "Passt");

        var after = inbox.getInboxFor(re);
        assertThat(after).noneMatch(i -> i.key().equals("PROJ-970") && i.taskType().equals("GATE_1_APPROVAL"));
    }

    @Test
    void showsGate2AcceptanceForQaAndRe() {
        var qa = personas.findById("sara").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-971", "Inbox Gate 2", "Test", "FEATURE", "HIGH", "inbox-g2", "lena"));
        stages.systemMove(item.getId(), Stage.IN_ACCEPTANCE, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        var before = inbox.getInboxFor(qa);
        assertThat(before).anyMatch(i -> i.key().equals("PROJ-971") && i.taskType().equals("GATE_2_ACCEPTANCE"));

        acceptances.accept(spec, Role.QA, qa, "Abgenommen");

        var after = inbox.getInboxFor(qa);
        assertThat(after).noneMatch(i -> i.key().equals("PROJ-971") && i.taskType().equals("GATE_2_ACCEPTANCE"));
    }

    @Test
    void showsReleaseToProdWhenAccepted() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-972", "Inbox Release", "Test", "FEATURE", "HIGH", "inbox-rel", "lena"));
        stages.systemMove(item.getId(), Stage.ACCEPTED, "lena", "test");
        specs.save(new SpecVersion(item.getId(), 1));

        var items = inbox.getInboxFor(re);
        assertThat(items).anyMatch(i -> i.key().equals("PROJ-972") && i.taskType().equals("RELEASE_TO_PROD"));
    }
}
