package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.sdlc.contracts.factoryspec.AcceptanceCriterion;
import de.sdlc.contracts.factoryspec.Checksums;
import de.sdlc.contracts.factoryspec.FactorySpec;
import de.sdlc.contracts.factoryspec.FactorySpecParser;
import de.sdlc.contracts.factoryspec.TicketPlanItem;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Prüft, ob der SpecLab-Export vom gemeinsamen sdlc-contracts-Parser akzeptiert wird. */
class FactorySpecContractTest {

    private final FactorySpecMarkdownRenderer renderer = new FactorySpecMarkdownRenderer();

    @Test
    @DisplayName("Gerenderte factory-spec/v1-Datei wird vom gemeinsamen Parser gelesen")
    void renderedSpecParsesWithSharedParser() {
        FactorySpecDocument.Requirement zahlung = new FactorySpecDocument.Requirement(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                "Größenprüfung für Zahlungsbeträge",
                "Beträge über 10.000 € müssen geprüft werden.",
                List.of("Quelle: Prüfrichtlinie"),
                List.of(),
                List.of(
                        scenario("AK-3", "Großbetrag", "Betrag ist 12.000 €", "Prüfung wird angestoßen",
                                "Zahlung wartet auf Freigabe")));
        FactorySpecDocument.Requirement bestaetigung = new FactorySpecDocument.Requirement(
                UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
                "Bestätigung",
                "Der Kunde erhält eine Bestätigung.",
                List.of(),
                List.of(),
                List.of(
                        scenario("AK-1", "Kleinbetrag", "Betrag ist 20 €", "Zahlung wird erfasst",
                                "Bestätigung wird angezeigt"),
                        scenario("AK-2", "Abbruch", "Kunde bricht ab", "Zahlung wird verworfen",
                                "Kein Betrag wird belastet")));
        FactorySpecDocument document = new FactorySpecDocument(
                FactorySpecDocument.FORMAT,
                "PAY",
                "Zahlungsbestätigung für Größenprüfung",
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                1,
                "APPROVED",
                "Kunden sollen Großbeträge nachvollziehen können.",
                "Zahlungen mit Bestätigung und Größenprüfung erfassen.",
                "Keine Änderung am Zahlungskern.",
                List.of(),
                List.of(zahlung, bestaetigung),
                List.of(),
                List.of(),
                List.of());

        String markdown = renderer.render(document);

        FactorySpec spec = FactorySpecParser.parse(markdown);
        assertThat(spec.state()).isEqualTo("approved");
        assertThat(spec.acceptanceCriteria())
                .extracting(AcceptanceCriterion::id)
                .containsExactly("AK-1", "AK-2", "AK-3");
        assertThat(spec.ticketPlan()).isEmpty();
        assertThat(spec.checksum()).isEqualTo(Checksums.bodyChecksum(markdown));
    }

    @Test
    @DisplayName("Ticket-Plan mit zwei Positionen und Blocker wird vom gemeinsamen Parser gelesen")
    void renderedTicketPlanParsesWithSharedParser() {
        FactorySpecDocument.Requirement login = new FactorySpecDocument.Requirement(
                UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
                "Login",
                "Nutzer meldet sich an.",
                List.of(),
                List.of(),
                List.of(scenario("AK-1", "Login", "Nutzer ist registriert", "er meldet sich an",
                        "Sitzung ist aktiv")));
        FactorySpecDocument.Requirement logout = new FactorySpecDocument.Requirement(
                UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"),
                "Logout",
                "Nutzer meldet sich ab.",
                List.of(),
                List.of(),
                List.of(scenario("AK-2", "Logout", "Sitzung ist aktiv", "er meldet sich ab",
                        "Sitzung ist beendet")));
        FactorySpecDocument.PlanItem tp1 = new FactorySpecDocument.PlanItem(
                "REQ-1", "Login umsetzen", List.of("AK-1"), List.of(), "create", "");
        FactorySpecDocument.PlanItem tp2 = new FactorySpecDocument.PlanItem(
                "REQ-2", "Logout umsetzen", List.of("AK-2"), List.of("TP-1"), "create", "OPS-40");
        FactorySpecDocument document = new FactorySpecDocument(
                FactorySpecDocument.FORMAT,
                "AUTH",
                "An- und Abmeldung",
                UUID.fromString("11111111-1111-1111-1111-111111111111"),
                1,
                "APPROVED",
                "Sessions steuern",
                "Login und Logout bereitstellen.",
                "Bestehende Auth nutzen.",
                List.of(),
                List.of(login, logout),
                List.of(),
                List.of(),
                List.of(tp1, tp2));

        String markdown = renderer.render(document);

        assertThat(markdown).contains("## Ticket-Plan");
        assertThat(markdown.substring(markdown.indexOf("## Hintergrund"), markdown.indexOf("## Ticket-Plan")))
                .doesNotContain("### TP-");

        FactorySpec spec = FactorySpecParser.parse(markdown);
        assertThat(spec.ticketPlan()).hasSize(2);
        assertThat(spec.ticketPlan().get(0)).extracting(
                TicketPlanItem::id, TicketPlanItem::title, TicketPlanItem::requirement,
                TicketPlanItem::action, TicketPlanItem::scenarios, TicketPlanItem::blockedBy,
                TicketPlanItem::ticket)
                .containsExactly("TP-1", "Login umsetzen", "REQ-1", "create", List.of("AK-1"), List.of(), "");
        assertThat(spec.ticketPlan().get(1)).extracting(
                TicketPlanItem::id, TicketPlanItem::title, TicketPlanItem::action,
                TicketPlanItem::scenarios, TicketPlanItem::blockedBy, TicketPlanItem::ticket)
                .containsExactly("TP-2", "Logout umsetzen", "create", List.of("AK-2"), List.of("TP-1"), "OPS-40");
        assertThat(spec.checksum()).isEqualTo(Checksums.bodyChecksum(markdown));
    }

    private static FactorySpecDocument.Scenario scenario(String id, String title, String given, String when,
                                                         String then) {
        return new FactorySpecDocument.Scenario(id, title, given, when, then);
    }
}
