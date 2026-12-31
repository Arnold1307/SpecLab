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
            ---
            format: factory-spec/v1
            ref: 'PROJ-42'
            title: 'Payment retry'
            version: 2
            state: approved
            ---

            ## Ziel

            Failed payments are retried once.

            ## Nicht-Ziele

            - Manual retries

            ## Akzeptanzkriterien

            ### AK-1

            - **Gegeben** eine Zahlung fehlgeschlagen ist
            - **Wenn** fünf Minuten vergangen sind
            - **Dann** wird sie erneut versucht

            ## Hintergrund

            > SpecLab context
            """;

    @Test
    void validSharedMarkdownContractPasses() {
        assertThat(validator.validate(VALID)).isInstanceOf(Valid.class);
    }

    @Test
    void wrongFormatAndStatusAreReported() {
        String markdown = VALID.replace("factory-spec/v1", "factory-spec/v0").replace("state: approved", "state: released");
        assertProblems(markdown, "/frontmatter/format", "/frontmatter/state");
    }

    @Test
    void missingCriteriaAndFieldsAreReported() {
        String markdown = VALID.replace("### AK-1\n\n- **Gegeben** eine Zahlung fehlgeschlagen ist\n- **Wenn** fünf Minuten vergangen sind\n- **Dann** wird sie erneut versucht\n", "");
        assertProblems(markdown, "/acceptanceCriteria");
    }

    @Test
    void criterionPartsCannotBeEmptyOrTooLong() {
        String markdown = VALID.replace("- **Gegeben** eine Zahlung fehlgeschlagen ist", "- **Gegeben** ")
                .replace("- **Wenn** fünf Minuten vergangen sind", "- **Wenn** " + "x".repeat(301));
        assertProblems(markdown, "/acceptanceCriteria/0/given", "/acceptanceCriteria/0/when");
    }

    @Test
    void criteriaMustBeContiguousAndAtMostEight() {
        String markdown = VALID.replace("### AK-1", "### AK-2");
        assertProblems(markdown, "/acceptanceCriteria/0");
        String tooMany = VALID.replace("## Hintergrund", "### AK-2\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-3\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-4\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-5\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-6\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-7\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-8\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n### AK-9\n\n- **Gegeben** g\n- **Wenn** w\n- **Dann** t\n\n## Hintergrund");
        assertProblems(tooMany, "/acceptanceCriteria");
    }

    @Test
    void missingFrontmatterIsRejectedWithoutThrowing() {
        assertThat(validator.validate("## Ziel\n\nno frontmatter")).isInstanceOf(Invalid.class);
    }

    private void assertProblems(String markdown, String... paths) {
        var outcome = validator.validate(markdown);
        assertThat(outcome).isInstanceOf(Invalid.class);
        List<String> found = ((Invalid) outcome).errors().stream().map(Problem::path).toList();
        assertThat(found).contains(paths);
    }
}
