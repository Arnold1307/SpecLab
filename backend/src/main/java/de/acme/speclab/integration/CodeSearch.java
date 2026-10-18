package de.acme.speclab.integration;

import java.util.Map;
import java.util.Optional;

/** Code-Suche im Repo eines Projekts (GitLab). Zugangsdaten kommen aus den Einstellungen. */
public interface CodeSearch {

    /** Standard-Branch des Repos, leer wenn das Repo nicht existiert oder kein Zugriff besteht. */
    Optional<String> defaultBranch(String repoPath);

    /** Treffer als Schlüssel "Pfad:Lzeile", Wert ist der Snippet-Text. */
    Map<String, String> search(String repoPath, String branch, String query);
}
