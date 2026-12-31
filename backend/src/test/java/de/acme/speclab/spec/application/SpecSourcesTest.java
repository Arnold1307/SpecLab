package de.acme.speclab.spec.application;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Import(TestcontainersConfig.class)
class SpecSourcesTest {
    static final PersonaView LENA = new PersonaView("lena", "Lena", Role.RE, "#4f46e5");

    @Autowired WorkItemService items;
    @Autowired SpecService specs;
    @Autowired JdbcClient jdbc;
    UUID workItemId;

    @BeforeEach
    void prepare() {
        jdbc.sql("DELETE FROM work_item WHERE key = 'PROJ-347'").update();
        workItemId = items.createFromTicket("PROJ-347", LENA).id();
    }

    @Test
    void sourcesAndAssumptionsArePersistedAndRendered() {
        UUID kb = UUID.randomUUID();
        var req = new SpecDraft.RequirementDraft("core", "Retry", "Das System SHALL retry.",
                List.of(new SpecDraft.ScenarioDraft("Fehler", "ein Fehler", "wiederholen", "neuer Versuch", List.of())),
                List.of("kb:" + kb));
        SpecView v = specs.applyDraft(workItemId, new SpecDraft("w", "x", List.of(req), "", List.of("t"),
                List.of("Timeout: offen")), "lena");

        assertThat(v.requirements().get(0).sources()).containsExactly("kb:" + kb);
        assertThat(v.assumptions()).containsExactly("Timeout: offen");

        String md = SpecMarkdown.render(specs.get(v.id()));
        assertThat(md).contains("Quellen: kb:" + kb, "## Annahmen", "Timeout: offen");
    }
}
