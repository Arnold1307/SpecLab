package de.acme.speclab;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTest {
    @Test
    void modulesAreCycleFreeAndRespectBoundaries() {
        ApplicationModules.of(SpeclabApplication.class).verify();
    }
}
