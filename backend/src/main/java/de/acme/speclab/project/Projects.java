package de.acme.speclab.project;

import java.util.Set;

public interface Projects {
    void syncIdpGroups(String personaId, Set<String> idpGroups);
}
