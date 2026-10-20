package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.shared.KnowledgeContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SpecPackageRendererTest {

    private final UUID vid = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private final UUID requirementKey = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    private final SpecPackageRenderer renderer = new SpecPackageRenderer();

    @Test
    void headerHasVersionIdAndStatus() {
        String md = renderer.render(input("APPROVED", List.of()));
        assertThat(md).contains("Versions-ID: " + vid).contains("Status: APPROVED");
    }

    @Test
    void supersededIsMarked() {
        String md = renderer.render(input("SUPERSEDED", List.of()));
        assertThat(md).contains("Status: SUPERSEDED").contains("Veraltet");
    }

    @Test
    void requirementShowsSourcesAndKey() {
        String md = renderer.render(input("APPROVED", List.of(requirement())));
        assertThat(md).contains("Quellen: kb:0f0f0f0f-0000-0000-0000-000000000001, src/Pay.java:12");
        assertThat(md).contains("Schlüssel: " + requirementKey);
    }

    @Test
    void glossaryAndStandardsAppear() {
        String md = renderer.render(input("APPROVED", List.of()));
        assertThat(md).contains("## Glossar").contains("Zahlung").contains("Betrag in Cent");
        assertThat(md).contains("## Standards").contains("Logging").contains("Strukturiert loggen");
    }

    @Test
    void requirementTitleCannotInjectAHeading() {
        SpecPackageRenderer.RequirementEntry hostile = new SpecPackageRenderer.RequirementEntry(requirementKey,
                "Zahlung\n## Standards", "Text.", List.of(), List.of(), List.of());
        String md = renderer.render(input("APPROVED", List.of(hostile)));
        assertThat(md.lines().filter(l -> l.equals("## Standards"))).hasSize(1);
        assertThat(md).contains("### Zahlung ## Standards");
    }

    @Test
    void assumptionsAppear() {
        String md = renderer.render(input("APPROVED", List.of()));
        assertThat(md).contains("## Annahmen").contains("Zeitzone ist Europe/Berlin");
    }

    private SpecPackageRenderer.RequirementEntry requirement() {
        return new SpecPackageRenderer.RequirementEntry(requirementKey, "Zahlung erstellen", "Der Kunde zahlt.",
                List.of("kb:0f0f0f0f-0000-0000-0000-000000000001", "src/Pay.java:12"), List.of(),
                List.of(new SpecPackageRenderer.ScenarioEntry("Erfolg", "ein Betrag", "bezahlt wird", "ist die Zahlung verbucht")));
    }

    private SpecPackageRenderer.PackageInput input(String status, List<SpecPackageRenderer.RequirementEntry> reqs) {
        return new SpecPackageRenderer.PackageInput("PROJ-365", vid, 2, status, "Warum", "Was",
                List.of("Zeitzone ist Europe/Berlin"), reqs, List.of(),
                List.of(new KnowledgeContext.AcceptedEntry("GLOSSARY", "Zahlung", "Betrag in Cent")
                        , new KnowledgeContext.AcceptedEntry("STANDARD", "Logging", "Strukturiert loggen")));
    }
}
