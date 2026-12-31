package de.acme.speclab.feature;

import de.acme.speclab.shared.Stage;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Spaltennamen des Boards je Projekt. Die Phasen selbst sind fest; nur die Bezeichnung ist frei. */
public interface StageLabels {
    /** Die sechs Board-Phasen in Reihenfolge. */
    List<Stage> BOARD_STAGES = List.of(Stage.DRAFT, Stage.APPROVAL, Stage.IMPLEMENTATION, Stage.DEV_TEST, Stage.STAGING, Stage.PRODUCTION);

    /** Standardnamen der Phasen, wie sie vor einer Anpassung gelten. */
    Map<Stage, String> DEFAULTS = Map.of(Stage.DRAFT, "Entwurf", Stage.APPROVAL, "Freigabe",
            Stage.IMPLEMENTATION, "Umsetzung", Stage.DEV_TEST, "Dev-Test", Stage.STAGING, "Dev-Staging", Stage.PRODUCTION, "Production");

    /** Wirksame Namen der Board-Phasen im Projekt. Ohne Projekt: die Standardnamen. */
    Map<Stage, String> labelsFor(UUID projectId);

    /** Setzt den Namen einer Phase im Projekt. Ein leerer Name setzt auf den Standard zurück. */
    void rename(UUID projectId, Stage stage, String label);
}
