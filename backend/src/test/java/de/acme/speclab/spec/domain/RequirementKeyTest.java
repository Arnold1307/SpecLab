package de.acme.speclab.spec.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequirementKeyTest {

    @Test
    void copyAsNextKeepsRequirementKeyAndDependencies() {
        SpecVersion v1 = new SpecVersion(UUID.randomUUID(), 1);
        Requirement r = v1.addRequirement("core", "Login", "Der Benutzer meldet sich an.");
        String otherKey = UUID.randomUUID().toString();
        r.setDependsOn(List.of(otherKey));

        SpecVersion v2 = v1.copyAsNext();

        Requirement copied = v2.getRequirements().get(0);
        assertThat(copied.getRequirementKey()).isEqualTo(r.getRequirementKey());
        assertThat(copied.getDependsOn()).containsExactly(otherKey);
    }

    @Test
    void newRequirementGetsFreshKey() {
        SpecVersion v = new SpecVersion(UUID.randomUUID(), 1);
        Requirement first = v.addRequirement("core", "A", "a");
        Requirement second = v.addRequirement("core", "B", "b");

        assertThat(first.getRequirementKey()).isNotNull();
        assertThat(second.getRequirementKey()).isNotNull().isNotEqualTo(first.getRequirementKey());
    }
}
