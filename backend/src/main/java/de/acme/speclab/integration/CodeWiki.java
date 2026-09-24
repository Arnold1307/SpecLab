package de.acme.speclab.integration;

import java.util.List;
import java.util.Optional;

public interface CodeWiki {
    List<WikiPage> search(String query, String branch, int limit);
    Optional<WikiPage> get(String path, String branch);
    boolean exists(String ref);
}
