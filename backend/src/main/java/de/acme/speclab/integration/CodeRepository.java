package de.acme.speclab.integration;

import java.util.List;
import java.util.Map;

/** Read-only view of source code. Repository mutation belongs to the developer's local tooling. */
public interface CodeRepository {
    List<String> listBranches();
    Map<String, String> searchCodebase(String query);
}
