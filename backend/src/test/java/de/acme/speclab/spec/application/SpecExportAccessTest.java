package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.ProjectMemberships;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Role;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class SpecExportAccessTest {
    private final UUID ownProject = UUID.randomUUID();
    private final UUID otherProject = UUID.randomUUID();
    private final UUID workItemId = UUID.randomUUID();
    private final SpecVersionRepository versions = mock(SpecVersionRepository.class);
    private final WorkItems workItems = mock(WorkItems.class);
    private final Personas personas = mock(Personas.class);
    private final ProjectMemberships memberships = mock(ProjectMemberships.class);
    private final SpecExportAccess access = new SpecExportAccess(versions, workItems, personas, memberships);

    @BeforeEach
    void defaults() {
        when(workItems.getById(workItemId)).thenReturn(item(ownProject));
        when(personas.find("tom")).thenReturn(Optional.of(new PersonaView("tom", "Tom", Role.DEV, "#0891b2")));
        when(memberships.canExportSpecs(ownProject, "tom")).thenReturn(true);
    }

    @Test
    void approvedAndSupersededWithoutRejectionAreAllowed() {
        SpecVersion approved = version(v -> v.approve());
        SpecVersion superseded = version(v -> v.supersede());
        assertThat(access.check(approved.getId(), client(ownProject, "tom"))).isSameAs(approved);
        assertThat(access.check(superseded.getId(), client(ownProject, "tom"))).isSameAs(superseded);
    }

    @Test
    void revisedRejectedVersionIsNotFound() {
        SpecVersion rejected = version(v -> v.supersedeAfterChanges());
        assertThatThrownBy(() -> access.check(rejected.getId(), client(ownProject, "tom")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void draftIsNotFound() {
        SpecVersion draft = version(v -> { });
        assertThatThrownBy(() -> access.check(draft.getId(), client(ownProject, "tom")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void inReviewIsNotFound() {
        SpecVersion inReview = version(v -> v.submit());
        assertThatThrownBy(() -> access.check(inReview.getId(), client(ownProject, "tom")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void roleLessCreatorGetsDeniedEvenForMissingVersion() {
        when(personas.find("tom")).thenReturn(Optional.of(new PersonaView("tom", "Tom", Role.PO, "#0891b2")));
        assertThatThrownBy(() -> access.check(UUID.randomUUID(), client(ownProject, "tom")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exportOfOtherProjectIsNotFound() {
        when(memberships.canExportSpecs(otherProject, "tom")).thenReturn(true);
        SpecVersion approved = version(v -> v.approve());
        assertThatThrownBy(() -> access.check(approved.getId(), client(otherProject, "tom")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void exportWithoutProjectIsDenied() {
        SpecVersion approved = version(v -> v.approve());
        assertThatThrownBy(() -> access.check(approved.getId(), client(null, "tom")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exportWithoutProjectMembershipIsDenied() {
        when(memberships.canExportSpecs(ownProject, "tom")).thenReturn(false);
        SpecVersion approved = version(v -> v.approve());
        assertThatThrownBy(() -> access.check(approved.getId(), client(ownProject, "tom")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void exportDeniedAfterRoleChange() {
        when(personas.find("tom")).thenReturn(Optional.of(new PersonaView("tom", "Tom", Role.PO, "#0891b2")));
        SpecVersion approved = version(v -> v.approve());
        assertThatThrownBy(() -> access.check(approved.getId(), client(ownProject, "tom")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void clientNullIsDenied() {
        SpecVersion approved = version(v -> v.approve());
        assertThatThrownBy(() -> access.check(approved.getId(), null))
                .isInstanceOf(AccessDeniedException.class);
    }

    private SpecVersion version(java.util.function.Consumer<SpecVersion> status) {
        SpecVersion v = new SpecVersion(workItemId, 1);
        v.recordAuthorIfAbsent("tom");
        status.accept(v);
        when(versions.findById(v.getId())).thenReturn(Optional.of(v));
        return v;
    }

    private static ApiClientContext client(UUID projectId, String creator) {
        return new ApiClientContext(UUID.randomUUID(), projectId, creator);
    }

    private static WorkItemView item(UUID projectId) {
        return new WorkItemView(UUID.randomUUID(), projectId, "PROJ-1", null, null, null, "Titel", null, null, null,
                null, null, null, null, null, null);
    }
}
