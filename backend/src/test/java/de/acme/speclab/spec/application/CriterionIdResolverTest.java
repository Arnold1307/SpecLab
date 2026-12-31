package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.spec.domain.Requirement;
import de.acme.speclab.spec.domain.Scenario;
import de.acme.speclab.spec.domain.SpecVersion;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CriterionIdResolverTest {

    private final CriterionIdResolver resolver = new CriterionIdResolver();
    private final FactorySpecMarkdownRenderer renderer = new FactorySpecMarkdownRenderer();
    private final FactorySpecMapper mapper = new FactorySpecMapper(resolver);
    private final StructuralFactorySpecValidator validator = new StructuralFactorySpecValidator();
    private final UUID workItemId = UUID.randomUUID();

    @Test
    @DisplayName("Einzelne Version vergibt lückenlos AK-1, AK-2, ...")
    void singleVersionAssignsContiguousIds() {
        SpecVersion v1 = new SpecVersion(workItemId, 1);
        Requirement r1 = v1.addRequirement("core", "Req 1", "Text", List.of());
        Scenario s1 = r1.addScenario("Szenario 1", "g1", "w1", "t1", "GENERATED", List.of());
        Scenario s2 = r1.addScenario("Szenario 2", "g2", "w2", "t2", "GENERATED", List.of());

        Requirement r2 = v1.addRequirement("core", "Req 2", "Text", List.of());
        Scenario s3 = r2.addScenario("Szenario 3", "g3", "w3", "t3", "GENERATED", List.of());

        Map<UUID, String> ids = resolver.resolve(v1, List.of(v1));

        assertThat(ids.get(s1.getId())).isEqualTo("AK-1");
        assertThat(ids.get(s2.getId())).isEqualTo("AK-2");
        assertThat(ids.get(s3.getId())).isEqualTo("AK-3");
    }

    @Test
    @DisplayName("Folgeversion behält bestehende IDs (AK-1, AK-2), auch wenn neues Szenario vorn eingefügt wird")
    void nextVersionPreservesIdsWhenNewScenarioAddedInFront() {
        SpecVersion v1 = new SpecVersion(workItemId, 1);
        v1.setTexts("Warum", "Benutzer soll sich sicher einloggen können", "Design MD");
        Requirement r1v1 = v1.addRequirement("core", "Login", "Text", List.of());
        Scenario s1v1 = r1v1.addScenario("Erfolgreich", "gültige Daten", "Login", "erfolgreich", "GENERATED", List.of());
        Scenario s2v1 = r1v1.addScenario("Gesperrt", "ungültige Daten", "Login", "gesperrt", "GENERATED", List.of());

        // Initiales Mapping v1
        Map<UUID, String> idsV1 = resolver.resolve(v1, List.of(v1));
        assertThat(idsV1.get(s1v1.getId())).isEqualTo("AK-1");
        assertThat(idsV1.get(s2v1.getId())).isEqualTo("AK-2");

        // v2 über copyAsNext erzeugen
        SpecVersion v2 = v1.copyAsNext();
        Requirement r1v2 = v2.getRequirements().get(0);
        // Neues Szenario ganz vorne einfügen
        Scenario s3v2 = r1v2.addScenario("Zwei-Faktor", "2FA aktiv", "Code eingegeben", "bestätigt", "MANUAL", List.of());

        Map<UUID, String> idsV2 = resolver.resolve(v2, List.of(v1, v2));

        // Szenario 1 und 2 müssen ihre AK-1 und AK-2 behalten haben!
        Scenario s1v2 = r1v2.getScenarios().stream().filter(s -> s.getTitle().equals("Erfolgreich")).findFirst().orElseThrow();
        Scenario s2v2 = r1v2.getScenarios().stream().filter(s -> s.getTitle().equals("Gesperrt")).findFirst().orElseThrow();

        assertThat(idsV2.get(s1v2.getId())).isEqualTo("AK-1");
        assertThat(idsV2.get(s2v2.getId())).isEqualTo("AK-2");
        // Neues Szenario bekommt AK-3
        assertThat(idsV2.get(s3v2.getId())).isEqualTo("AK-3");

        // Markdown-Export prüfen: Kriterien werden nach AK-ID gerendert und sind für den Validator gültig
        FactorySpecDocument doc = mapper.map("PROJ-1", "Login", v2, List.of(v1, v2), List.of(), List.of(), List.of());
        String markdown = renderer.render(doc);

        assertThat(markdown).contains("### AK-1", "### AK-2", "### AK-3");
        var outcome = validator.validate(markdown);
        assertThat(outcome).isInstanceOf(FactorySpecValidator.Valid.class);
    }

    @Test
    @DisplayName("Bearbeitetes Szenario behält ID über scenarioKey trotz geändertem Text")
    void editedScenarioRetainsIdViaKey() {
        SpecVersion v1 = new SpecVersion(workItemId, 1);
        Requirement r1 = v1.addRequirement("core", "Req", "Text", List.of());
        Scenario s1 = r1.addScenario("Titel", "alt gegeben", "alt wenn", "alt dann", "GENERATED", List.of());
        resolver.resolve(v1, List.of(v1));

        SpecVersion v2 = v1.copyAsNext();
        Scenario s1v2 = v2.getRequirements().get(0).getScenarios().get(0);
        s1v2.update("Neuer Titel", "neu gegeben", "neu wenn", "neu dann");

        Map<UUID, String> idsV2 = resolver.resolve(v2, List.of(v1, v2));
        assertThat(idsV2.get(s1v2.getId())).isEqualTo("AK-1");
    }

    @Test
    @DisplayName("Ungekeyte Szenarien matchen stabil über semantischen Inhalt (Gegeben/Wenn/Dann)")
    void unkeyedScenariosMatchViaSemanticHash() {
        SpecVersion v1 = new SpecVersion(workItemId, 1);
        Requirement r1 = v1.addRequirement("core", "Req 1", "Text", List.of());
        r1.addScenario("Titel 1", "gegeben 1", "wenn 1", "dann 1", "GENERATED", List.of());
        resolver.resolve(v1, List.of(v1));

        // v2 unabhängig instanziiert ohne copyAsNext, aber mit gleichem semantischen Inhalt
        SpecVersion v2 = new SpecVersion(workItemId, 2);
        Requirement r2 = v2.addRequirement("core", "Anderer Req-Titel", "Text", List.of());
        Scenario sNew = r2.addScenario("Neuer Titel", "gegeben 1", "wenn 1", "dann 1", "GENERATED", List.of());

        Map<UUID, String> idsV2 = resolver.resolve(v2, List.of(v1, v2));
        assertThat(idsV2.get(sNew.getId())).isEqualTo("AK-1");
    }

    @Test
    @DisplayName("Gelöschtes Szenario führt nicht zu ID-Wiederverwendung")
    void deletedScenarioDoesNotCauseIdReuse() {
        SpecVersion v1 = new SpecVersion(workItemId, 1);
        Requirement r1 = v1.addRequirement("core", "Req", "Text", List.of());
        r1.addScenario("Szenario 1", "g1", "w1", "t1", "GENERATED", List.of());
        r1.addScenario("Szenario 2", "g2", "w2", "t2", "GENERATED", List.of());
        resolver.resolve(v1, List.of(v1));

        // v2 hat Szenario 1 nicht mehr, dafür ein neues Szenario 3
        SpecVersion v2 = new SpecVersion(workItemId, 2);
        Requirement r2 = v2.addRequirement("core", "Req", "Text", List.of());
        Scenario s2v2 = r2.addScenario("Szenario 2", "g2", "w2", "t2", "GENERATED", List.of());
        Scenario s3v2 = r2.addScenario("Szenario 3", "g3", "w3", "t3", "GENERATED", List.of());

        Map<UUID, String> idsV2 = resolver.resolve(v2, List.of(v1, v2));
        assertThat(idsV2.get(s2v2.getId())).isEqualTo("AK-2");
        // Szenario 3 muss AK-3 bekommen, nicht AK-1 wiederverwenden
        assertThat(idsV2.get(s3v2.getId())).isEqualTo("AK-3");
    }
}
