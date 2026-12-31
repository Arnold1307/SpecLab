package de.acme.speclab.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.infrastructure.KnowledgeSourceRepository;
import de.acme.speclab.release.ReleaseSummary;
import de.acme.speclab.release.Releases;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.SpecReleased;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ReleasedSpecBackflowTest {

    static final UUID PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    final UUID item = UUID.randomUUID();
    final UUID spec = UUID.randomUUID();
    final UUID release = UUID.randomUUID();

    final KnowledgeSourceRepository sources = mock(KnowledgeSourceRepository.class);
    final WorkItems workItems = mock(WorkItems.class);
    final Specs specs = mock(Specs.class);
    final Releases releases = mock(Releases.class);
    final ReleasedSpecBackflow backflow = new ReleasedSpecBackflow(sources, workItems, specs, releases);

    void givenReleasedFeature() {
        when(workItems.getById(item)).thenReturn(new WorkItemView(item, PROJECT, "PROJ-347", "FEATURE", "cat", "hoch",
                "Zahlungen", "Wiederholung", null, Stage.RELEASED, null, null, null, null, Instant.now(), Instant.now()));
        when(specs.latestFor(item)).thenReturn(Optional.of(new SpecSummary(spec, item, 2, "APPROVED", false, false,
                "https://gitlab.acme.internal/app/-/merge_requests/12", Instant.now(), null)));
        when(specs.renderedMarkdown(spec)).thenReturn("# PROJ-347 – Spec v2");
        when(releases.traceSummary(item)).thenReturn(Optional.of(
                new ReleaseSummary(release, "RELEASED", LocalDateTime.now(), LocalDateTime.now(), "abc123")));
    }

    @Test
    void releasedSpecBecomesAcceptedSpecSourceWithOrigin() {
        givenReleasedFeature();

        backflow.on(new SpecReleased(item, release));

        var captor = ArgumentCaptor.forClass(KnowledgeSource.class);
        verify(sources).save(captor.capture());
        KnowledgeSource saved = captor.getValue();
        assertThat(saved.getProjectId()).isEqualTo(PROJECT);
        assertThat(saved.getKind()).isEqualTo(KnowledgeKind.SPEC);
        assertThat(saved.getTitle()).isEqualTo("PROJ-347: Zahlungen");
        assertThat(saved.getContent()).isEqualTo("# PROJ-347 – Spec v2");
        assertThat(saved.getCreatedBy()).isEqualTo(ReleasedSpecBackflow.SYSTEM_AUTHOR);
        assertThat(saved.getOriginWorkItemId()).isEqualTo(item);
        assertThat(saved.getOriginSpecVersionId()).isEqualTo(spec);
        assertThat(saved.getOriginReleaseId()).isEqualTo(release);
        assertThat(saved.getOriginMergeRequest()).isEqualTo("https://gitlab.acme.internal/app/-/merge_requests/12");
        assertThat(saved.getOriginCommitSha()).isEqualTo("abc123");
    }

    @Test
    void sameReleaseIsNotImportedTwice() {
        when(sources.existsByOriginReleaseId(release)).thenReturn(true);

        backflow.on(new SpecReleased(item, release));

        verify(sources, never()).save(any());
    }

    @Test
    void featureWithoutSpecIsSkipped() {
        when(sources.existsByOriginReleaseId(release)).thenReturn(false);
        when(workItems.getById(item)).thenReturn(new WorkItemView(item, PROJECT, "PROJ-1", "FEATURE", "cat", "hoch",
                "Ohne Spec", null, null, Stage.RELEASED, null, null, null, null, Instant.now(), Instant.now()));
        when(specs.latestFor(item)).thenReturn(Optional.empty());

        backflow.on(new SpecReleased(item, release));

        verify(sources, never()).save(any());
    }
}
