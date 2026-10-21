package de.acme.speclab.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.knowledge.application.KnowledgeService;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.domain.KnowledgeStatus;
import de.acme.speclab.shared.DomainRuleViolation;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfig.class)
@TestPropertySource(properties = {"speclab.ai.api-key-present=test-key"})
@Transactional
class KnowledgeProposalsTest {

    @Autowired KnowledgeProposals proposals;
    @Autowired KnowledgeService service;

    final UUID project = UUID.fromString("00000000-0000-0000-0000-000000000001");
    final UUID workItem = UUID.randomUUID();
    final UUID retro = UUID.randomUUID();

    @Test
    void proposalFromRetroIsProposedWithOrigin() {
        KnowledgeProposals.ProposalRef ref =
                proposals.proposeFromRetro(project, workItem, retro, "GLOSSARY", "Retry", "Wiederholung", "re-lena");

        assertThat(ref.reused()).isFalse();
        KnowledgeSource s = service.get(project, ref.knowledgeId());
        assertThat(s.getStatus()).isEqualTo(KnowledgeStatus.PROPOSED);
        assertThat(s.getOriginWorkItemId()).isEqualTo(workItem);
        assertThat(s.getOriginRetroId()).isEqualTo(retro);
    }

    @Test
    void openProposalWithSameTitleIsReused() {
        KnowledgeSource existing = service.propose(project, "Retry", KnowledgeKind.GLOSSARY, "Alt", "re-lena",
                workItem, null);

        KnowledgeProposals.ProposalRef ref =
                proposals.proposeFromRetro(project, workItem, retro, "GLOSSARY", "Retry", "Neu", "re-lena");

        assertThat(ref.reused()).isTrue();
        assertThat(ref.knowledgeId()).isEqualTo(existing.getId());
        assertThat(service.get(project, existing.getId()).getOriginRetroId()).isNull();
    }

    @Test
    void unsupportedKindIsRejected() {
        assertThatThrownBy(() -> proposals.proposeFromRetro(project, workItem, retro, "FILE", "T", "X", "re-lena"))
                .isInstanceOf(DomainRuleViolation.class);
    }

    @Test
    void statesReportAcceptedAndMissing() {
        UUID accepted = proposals.proposeFromRetro(project, workItem, retro, "DECISION", "A", "x", "re-lena").knowledgeId();
        UUID open = proposals.proposeFromRetro(project, workItem, retro, "STANDARD", "B", "x", "re-lena").knowledgeId();
        UUID deleted = proposals.proposeFromRetro(project, workItem, retro, "RETRO", "C", "x", "re-lena").knowledgeId();
        service.acceptProposal(project, accepted, null, null);
        service.rejectProposal(project, deleted);

        Map<UUID, String> states = proposals.states(project, List.of(accepted, open, deleted));

        assertThat(states).containsEntry(accepted, "ACCEPTED").containsEntry(open, "PROPOSED")
                .doesNotContainKey(deleted);
    }

    @Test
    void proposalIsNotInContextUntilAccepted() {
        UUID id = proposals.proposeFromRetro(project, workItem, retro, "GLOSSARY", "Kontextbegriff", "x", "re-lena")
                .knowledgeId();
        assertThat(service.forProject(project, 10_000)).doesNotContain("Kontextbegriff");

        service.acceptProposal(project, id, null, null);

        assertThat(service.forProject(project, 10_000)).contains("Kontextbegriff");
    }
}
