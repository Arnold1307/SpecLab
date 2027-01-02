package de.acme.speclab.release.api;

import de.acme.speclab.release.application.ReleaseService;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.WorkItemAccess;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReleaseGateControllerTest {

    private final WorkItemAccess access = mock(WorkItemAccess.class);

    @Test
    void returnsApprovedGate3StatusJsonPayload() {
        ReleaseService service = mock(ReleaseService.class);
        UUID releaseId = UUID.randomUUID();
        var expected = new ReleaseService.Gate3Status(
                "SPEC-GP-PASSWD", releaseId, "SPEC-GP-PASSWD", 3,
                "approved", "RELEASED", "RELEASED", LocalDateTime.of(2026, 11, 26, 12, 0));
        when(service.gate3Status("SPEC-GP-PASSWD")).thenReturn(expected);

        var response = new ReleaseGateController(service, access).gate3("SPEC-GP-PASSWD");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(expected);
        assertThat(response.getBody().status()).isEqualTo("approved");
    }

    @Test
    void propagatesNotFoundForUnknownReleaseVersion() {
        ReleaseService service = mock(ReleaseService.class);
        when(service.gate3Status("v0.0.0-missing")).thenThrow(new NotFoundException("Release nicht gefunden"));

        assertThatThrownBy(() -> new ReleaseGateController(service, access).gate3("v0.0.0-missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void hidesReleasesOfForeignProjects() {
        ReleaseService service = mock(ReleaseService.class);
        when(service.gate3Status("SPEC-9")).thenReturn(new ReleaseService.Gate3Status(
                "SPEC-9", UUID.randomUUID(), "SPEC-9", 3, "approved", "RELEASED", "RELEASED", null));
        when(access.read("SPEC-9")).thenThrow(new NotFoundException("Projekt nicht gefunden."));

        assertThatThrownBy(() -> new ReleaseGateController(service, access).gate3("SPEC-9"))
                .isInstanceOf(NotFoundException.class);
    }
}
