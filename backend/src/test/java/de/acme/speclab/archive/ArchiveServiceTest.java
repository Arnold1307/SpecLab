package de.acme.speclab.archive;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.archive.application.ArchiveService;
import de.acme.speclab.archive.domain.ChangelogEntry;
import de.acme.speclab.archive.infrastructure.ChangelogRepository;
import de.acme.speclab.feature.application.StageRules;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecStatus;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import({TestcontainersConfig.class, ArchiveService.class, StageService.class, StageRules.class})
class ArchiveServiceTest {
    @Autowired ArchiveService archive;
    @Autowired SpecVersionRepository specs;
    @Autowired ChangelogRepository changelog;
    @Autowired StageService stages;
    @Autowired PersonaRepository personas;
    @Autowired WorkItemRepository workItems;

    @Test
    void archivesSpecAndRecordsChangelog() {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-990", "Archive Feature", "Test", "FEATURE", "HIGH", "archive-test", "lena"));
        stages.systemMove(item.getId(), Stage.RELEASED, "lena", "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        archive.archiveSpec(spec, re, "Feature live und stabil");

        assertThat(spec.getStatus()).isEqualTo(SpecStatus.ARCHIVED);
        assertThat(item.getStage()).isEqualTo(Stage.ARCHIVED);

        var entries = archive.getChangelog(spec);
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).getEntryType()).isEqualTo(ChangelogEntry.EntryType.RELEASED);
        assertThat(entries.get(0).getDescription()).isEqualTo("Feature live und stabil");
    }

    @Test
    void ordersChangelogDescending() throws InterruptedException {
        var re = personas.findById("lena").orElseThrow();
        var item = workItems.save(WorkItem.fromTicket("PROJ-991", "Changelog Order", "Test", "FEATURE", "HIGH", "order-test", "lena"));
        var spec = specs.save(new SpecVersion(item.getId(), 1));

        archive.recordChange(spec, ChangelogEntry.EntryType.CREATED, "Erstellt", "Spec erstellt", re);
        Thread.sleep(50);
        archive.recordChange(spec, ChangelogEntry.EntryType.APPROVED, "Freigegeben", "Gate 1 ok", re);

        var entries = archive.getChangelog(spec);
        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).getEntryType()).isEqualTo(ChangelogEntry.EntryType.APPROVED);
        assertThat(entries.get(1).getEntryType()).isEqualTo(ChangelogEntry.EntryType.CREATED);
    }
}
