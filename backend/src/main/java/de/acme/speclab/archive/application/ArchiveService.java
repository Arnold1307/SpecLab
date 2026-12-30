package de.acme.speclab.archive.application;

import de.acme.speclab.archive.api.ChangelogView;
import de.acme.speclab.archive.domain.ChangelogEntry;
import de.acme.speclab.archive.infrastructure.ChangelogRepository;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ArchiveService {
    private final ChangelogRepository changelog;
    private final StageService stages;
    private final EntityManager em;

    public ArchiveService(ChangelogRepository changelog, StageService stages, EntityManager em) {
        this.changelog = changelog;
        this.stages = stages;
        this.em = em;
    }

    public void archiveSpec(UUID specVersionId, String personaId, String summary) {
        SpecVersion spec = em.find(SpecVersion.class, specVersionId);
        Persona archivedBy = personaId != null ? em.getReference(Persona.class, personaId) : null;
        archiveSpec(spec, archivedBy, summary);
    }

    public void archiveSpec(SpecVersion spec, Persona archivedBy, String summary) {
        spec.archive();

        var entry = new ChangelogEntry(
            spec,
            ChangelogEntry.EntryType.RELEASED,
            "Freigegeben live",
            summary == null ? "" : summary,
            archivedBy
        );
        changelog.save(entry);

        stages.systemMove(spec.getWorkItemId(), Stage.ARCHIVED,
                archivedBy != null ? archivedBy.getId() : null, "Spec archived");
    }

    public void recordChange(UUID specVersionId, ChangelogEntry.EntryType type, String title, String description, String personaId) {
        SpecVersion spec = em.getReference(SpecVersion.class, specVersionId);
        Persona by = personaId != null ? em.getReference(Persona.class, personaId) : null;
        recordChange(spec, type, title, description, by);
    }

    public void recordChange(SpecVersion spec, ChangelogEntry.EntryType type, String title, String description, Persona by) {
        var entry = new ChangelogEntry(spec, type, title, description, by);
        changelog.save(entry);
    }

    @Transactional(readOnly = true)
    public List<ChangelogEntry> getChangelog(SpecVersion spec) {
        return changelog.findBySpecVersionIdOrderByChangedAtDesc(spec.getId());
    }

    @Transactional(readOnly = true)
    public List<ChangelogView> changelogFor(UUID specVersionId) {
        return changelog.findBySpecVersionIdOrderByChangedAtDesc(specVersionId)
                .stream()
                .map(ChangelogView::from)
                .toList();
    }
}
