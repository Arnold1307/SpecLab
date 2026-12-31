package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import java.net.URI;
import java.util.UUID;
import java.lang.reflect.Constructor;
import org.junit.jupiter.api.Test;

class ActorHandoffPropertiesTest {
    @Test void tokenAbsenceDisablesDeliveryWithoutInvalidatingLocalConfiguration() {
        var props = new ActorHandoffProperties(URI.create("http://localhost:8082"),
                UUID.fromString("b1000000-0000-0000-0000-000000000001"), "");
        assertThat(props.enabled()).isFalse();
        assertThat(props.toString()).doesNotContain("token-value");
    }

    @Test void deliveryRequiresRuntimeToken() {
        var props = new ActorHandoffProperties(URI.create("http://localhost:8082"),
                UUID.fromString("b1000000-0000-0000-0000-000000000001"), "runtime-secret");
        assertThat(props.enabled()).isTrue();
        assertThat(props.toString()).doesNotContain("runtime-secret");
    }

    @Test void exportServiceRetainsLegacyTestConstructor() throws Exception {
        Constructor<FactorySpecExportService> constructor = FactorySpecExportService.class.getConstructor(
                de.acme.speclab.spec.application.SpecExportAccess.class,
                de.acme.speclab.feature.WorkItems.class,
                de.acme.speclab.workshop.WorkshopDecisions.class,
                de.acme.speclab.shared.KnowledgeContext.class,
                FactorySpecMapper.class,
                FactorySpecMarkdownRenderer.class,
                TicketPlanService.class,
                FactorySpecValidator.class,
                org.springframework.context.ApplicationEventPublisher.class);
        assertThat(constructor).isNotNull();
    }
}
