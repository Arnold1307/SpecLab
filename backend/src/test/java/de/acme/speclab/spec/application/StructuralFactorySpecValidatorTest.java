package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Problem;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import java.util.List;
import org.junit.jupiter.api.Test;

class StructuralFactorySpecValidatorTest {
    private final StructuralFactorySpecValidator validator = new StructuralFactorySpecValidator();

    private static final String VALID = """
            {"format":"factory-spec/v1","workItemKey":"PROJ-1","specVersionId":"11111111-1111-1111-1111-111111111111",
             "versionNo":2,"status":"APPROVED","why":"w","what":"x","assumptions":[],
             "requirements":[
               {"key":"aaaa","title":"Login","text":"Anmelden","sources":[],"dependsOn":[],
                "scenarios":[{"title":"ok","given":"g","when":"w","then":"t"}]},
               {"key":"bbbb","title":"Logout","text":"Abmelden","sources":[],"dependsOn":["aaaa"],
                "scenarios":[{"title":"ok","given":"g","when":"w","then":"t"}]}],
             "decisions":[{"topic":"Sprache","status":"DECIDED","text":"Deutsch"}],
             "knowledge":[{"kind":"GLOSSARY","title":"Spec","text":"Vertrag"}]}
            """;

    @Test
    void completePackagePasses() {
        assertThat(validator.validate(VALID)).isInstanceOf(Valid.class);
    }

    @Test
    void wrongFormatAndStatusAreReported() {
        String json = VALID.replace("factory-spec/v1", "factory-spec/v0").replace("APPROVED", "DRAFT");
        assertProblems(json, "/format", "/status");
    }

    @Test
    void missingRequirementsAreReported() {
        String json = "{\"format\":\"factory-spec/v1\",\"workItemKey\":\"PROJ-1\",\"specVersionId\":\"x\","
                + "\"versionNo\":1,\"status\":\"APPROVED\",\"requirements\":[]}";
        assertProblems(json, "/requirements");
    }

    @Test
    void requirementWithoutScenarioAndBlankTextIsReported() {
        String json = "{\"format\":\"factory-spec/v1\",\"workItemKey\":\"PROJ-1\",\"specVersionId\":\"x\","
                + "\"versionNo\":1,\"status\":\"APPROVED\",\"requirements\":["
                + "{\"key\":\"aaaa\",\"title\":\"Login\",\"text\":\" \",\"sources\":[],\"dependsOn\":[],\"scenarios\":[]}]}";
        assertProblems(json, "/requirements/0/text", "/requirements/0/scenarios");
    }

    @Test
    void dependencyOnUnknownRequirementIsReported() {
        String json = VALID.replace("\"dependsOn\":[\"aaaa\"]", "\"dependsOn\":[\"zzzz\"]");
        assertProblems(json, "/requirements/1/dependsOn/0");
    }

    @Test
    void duplicateRequirementKeyIsReported() {
        String json = VALID.replace("\"key\":\"bbbb\"", "\"key\":\"aaaa\"");
        assertProblems(json, "/requirements/1/key");
    }

    @Test
    void invalidJsonIsRejectedWithoutThrowing() {
        var outcome = validator.validate("{nicht json");
        assertThat(outcome).isInstanceOf(Invalid.class);
    }

    private void assertProblems(String json, String... paths) {
        var outcome = validator.validate(json);
        assertThat(outcome).isInstanceOf(Invalid.class);
        List<String> found = ((Invalid) outcome).errors().stream().map(Problem::path).toList();
        assertThat(found).contains(paths);
    }
}
