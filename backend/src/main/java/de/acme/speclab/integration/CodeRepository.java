package de.acme.speclab.integration;

import java.util.Map;

/** Read-only view of source code. Repository mutation belongs to the developer's local tooling. */
public interface CodeRepository {
    Map<String, String> searchCodebase(String query);
}
