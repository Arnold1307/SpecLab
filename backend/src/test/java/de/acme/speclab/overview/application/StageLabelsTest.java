package de.acme.speclab.overview.application;

import static org.assertj.core.api.Assertions.assertThat;

import de.acme.speclab.shared.Stage;
import org.junit.jupiter.api.Test;

/** Der Verlauf nennt jede Phase beim Namen. Ohne Eintrag stand dort „null · Gate 1: …“. */
class StageLabelsTest {
    @Test
    void everyStageHasALabel() {
        assertThat(BoardService.LABELS).containsOnlyKeys(Stage.values());
    }
}
