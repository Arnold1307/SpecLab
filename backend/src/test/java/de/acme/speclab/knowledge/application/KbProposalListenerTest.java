package de.acme.speclab.knowledge.application;

import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.domain.KnowledgeStatus;
import de.acme.speclab.knowledge.infrastructure.KnowledgeSourceRepository;
import de.acme.speclab.shared.events.KbProposalsSuggested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class KbProposalListenerTest {
    final KnowledgeSourceRepository repo = mock(KnowledgeSourceRepository.class);
    final KbProposalListener listener = new KbProposalListener(new KnowledgeService(repo));
    final UUID project = UUID.randomUUID();
    final UUID workItem = UUID.randomUUID();

    private KbProposalsSuggested event() {
        return new KbProposalsSuggested(workItem, project,
                List.of(new KbProposalsSuggested.Proposal("GLOSSARY", "Retry", "Wiederholung eines Zahlungsversuchs")),
                "lena");
    }

    @Test
    void createsProposedEntryWithOriginWorkItem() {
        when(repo.save(any(KnowledgeSource.class))).thenAnswer(i -> i.getArgument(0));
        listener.on(event());

        ArgumentCaptor<KnowledgeSource> saved = ArgumentCaptor.forClass(KnowledgeSource.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(KnowledgeStatus.PROPOSED);
        assertThat(saved.getValue().getKind()).isEqualTo(KnowledgeKind.GLOSSARY);
        assertThat(saved.getValue().getOriginWorkItemId()).isEqualTo(workItem);
    }

    @Test
    void duplicateDeliveryCreatesNothingNew() {
        when(repo.existsByProjectIdAndStatusAndTitleAndOriginWorkItemId(eq(project), eq(KnowledgeStatus.PROPOSED),
                anyString(), any())).thenReturn(true);

        listener.on(event());

        verify(repo, never()).save(any());
    }
}
