package de.acme.speclab.integration;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.integration.infrastructure.LocalRepoAdapter;
import de.acme.speclab.spec.application.SpecService;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodeRepositoryReadOnlyTest {

    private static final List<String> WRITE_METHODS = List.of("openMergeRequest", "merge");

    @Test
    void codeRepositoryPortHasNoWriteMethods() {
        assertThat(methodNames(CodeRepository.class)).doesNotContainAnyElementsOf(WRITE_METHODS);
    }

    @Test
    void localRepoAdapterHasNoWriteMethods() {
        assertThat(methodNames(LocalRepoAdapter.class)).doesNotContainAnyElementsOf(WRITE_METHODS);
    }

    @Test
    void specServiceHoldsNoCodeRepository() {
        assertThat(Arrays.stream(SpecService.class.getDeclaredFields()).map(Field::getType)
                .anyMatch(CodeRepository.class::equals)).isFalse();
    }

    private static List<String> methodNames(Class<?> type) {
        return Arrays.stream(type.getMethods()).map(Method::getName).toList();
    }
}
