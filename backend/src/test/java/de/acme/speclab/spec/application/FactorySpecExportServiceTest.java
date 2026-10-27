package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.shared.events.FactorySpecExportRejected;
import de.acme.speclab.shared.events.FactorySpecExported;
import de.acme.speclab.spec.application.FactorySpecExportService.Delivered;
import de.acme.speclab.spec.application.FactorySpecExportService.NotConfigured;
import de.acme.speclab.spec.application.FactorySpecExportService.Rejected;
import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Problem;
import de.acme.speclab.spec.application.FactorySpecValidator.Unavailable;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

class FactorySpecExportServiceTest {
    private final UUID projectId = UUID.randomUUID();
    private final UUID workItemId = UUID.randomUUID();
    private final SpecExportAccess access = mock(SpecExportAccess.class);
    private final WorkItems workItems = mock(WorkItems.class);
    private final WorkshopDecisions decisions = mock(WorkshopDecisions.class);
    private final KnowledgeContext knowledge = mock(KnowledgeContext.class);
    private final TicketPlanService ticketPlans = mock(TicketPlanService.class);
    private final FactorySpecValidator validator = mock(FactorySpecValidator.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final FactorySpecExportService service = new FactorySpecExportService(
            access, workItems, decisions, knowledge, new FactorySpecMapper(), new FactorySpecMarkdownRenderer(),
            ticketPlans, validator, events);
    private final ApiClientContext client = new ApiClientContext(UUID.randomUUID(), projectId, "tom");
    private SpecVersion version;

    @BeforeEach
    void defaults() {
        version = new SpecVersion(workItemId, 2);
        var requirement = version.addRequirement("cap", "Login sperren", "Nach drei Fehlversuchen sperren.", List.of("Ticket-42"));
        requirement.addScenario("Sperren nach Fehlversuchen", "drei Fehlversuche vorliegen", "ein weiterer Versuch erfolgt",
                "das Konto gesperrt", "MANUAL", List.of());
        version.approve();
        when(access.check(any(), any())).thenReturn(version);
        when(workItems.getById(workItemId)).thenReturn(new WorkItemView(workItemId, projectId, "PROJ-7", null, null, null,
                "Titel", null, null, null, null, null, null, null, null, null));
        when(decisions.decisionsFor(workItemId)).thenReturn(List.of());
        when(knowledge.acceptedOfKinds(any(), anySet())).thenReturn(List.of());
        when(ticketPlans.preview(version.getId())).thenReturn(new TicketPlan(version.getId(), List.of()));
    }

    @Test
    void validPackageIsDeliveredWithHashAndAuditEvent() {
        when(validator.validate(anyString())).thenReturn(new Valid());

        Delivered result = (Delivered) service.export(version.getId(), client);

        assertThat(result.markdown()).contains("format: factory-spec/v1", "ref: 'PROJ-7'", "title: 'Titel'",
                "## Ziel", "### AK-1", "Login sperren");
        assertThat(result.sha256()).startsWith("sha256:").hasSize("sha256:".length() + 64);
        verify(events).publishEvent(new FactorySpecExported(version.getId(), "tom", result.sha256()));
    }

    @Test
    void sameVersionGivesSameHash() {
        when(validator.validate(anyString())).thenReturn(new Valid());

        String first = ((Delivered) service.export(version.getId(), client)).sha256();
        String second = ((Delivered) service.export(version.getId(), client)).sha256();

        assertThat(first).isEqualTo(second);
    }

    @Test
    void invalidPackageReturnsErrorsAndNoContent() {
        List<Problem> errors = List.of(new Problem("/requirements/0/title", "fehlt"));
        when(validator.validate(anyString())).thenReturn(new Invalid(errors));

        Rejected result = (Rejected) service.export(version.getId(), client);

        assertThat(result.errors()).isEqualTo(errors);
        verify(events, never()).publishEvent(any(FactorySpecExported.class));
        verify(events).publishEvent(new FactorySpecExportRejected(version.getId(), "tom", "INVALID", "1 Validierungsfehler"));
    }

    @Test
    void missingValidatorFailsClosed() {
        when(validator.validate(anyString())).thenReturn(new Unavailable("nicht eingerichtet"));

        NotConfigured result = (NotConfigured) service.export(version.getId(), client);

        assertThat(result.reason()).isEqualTo("nicht eingerichtet");
        verify(events, never()).publishEvent(any(FactorySpecExported.class));
        verify(events).publishEvent(new FactorySpecExportRejected(version.getId(), "tom", "VALIDATOR_UNAVAILABLE", "nicht eingerichtet"));
    }

    @Test
    void accessDeniedNeverReachesTheValidator() {
        when(access.check(any(), any())).thenThrow(new AccessDeniedException("kein Zugriff"));

        assertThatThrownBy(() -> service.export(version.getId(), client)).isInstanceOf(AccessDeniedException.class);
        verify(validator, never()).validate(anyString());
    }
}
