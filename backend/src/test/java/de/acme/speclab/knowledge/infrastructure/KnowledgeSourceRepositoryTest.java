package de.acme.speclab.knowledge.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.persona.infrastructure.PersonaRepository;
import de.acme.speclab.shared.Role;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(TestcontainersConfig.class)
class KnowledgeSourceRepositoryTest {

    static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired KnowledgeSourceRepository sources;
    @Autowired ProjectRepository projects;
    @Autowired PersonaRepository personas;

    @Test
    void listsOnlySourcesOfTheGivenProjectNewestFirst() {
        personas.saveAndFlush(new Persona("kb-author", "KB Autor", Role.RE, "#3b82f6"));
        Project other = projects.saveAndFlush(new Project("KBOTHER", "Anderes", null, "standard-approval"));
        sources.saveAndFlush(new KnowledgeSource(DEFAULT_PROJECT, "alt", KnowledgeKind.TEXT, null, "a", "kb-author"));
        sources.saveAndFlush(new KnowledgeSource(DEFAULT_PROJECT, "neu", KnowledgeKind.FILE, "neu.md", "b", "kb-author"));
        KnowledgeSource foreign = sources.saveAndFlush(
                new KnowledgeSource(other.getId(), "fremd", KnowledgeKind.TEXT, null, "c", "kb-author"));

        List<KnowledgeSource> list = sources.findByProjectIdOrderByCreatedAtDesc(DEFAULT_PROJECT);

        assertThat(list).extracting(KnowledgeSource::getTitle).containsExactly("neu", "alt");
        assertThat(sources.findByIdAndProjectId(foreign.getId(), DEFAULT_PROJECT)).isEmpty();
        assertThat(sources.findByIdAndProjectId(foreign.getId(), other.getId())).isPresent();
    }
}
