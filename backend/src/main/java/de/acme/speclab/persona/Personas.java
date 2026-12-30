package de.acme.speclab.persona;

import de.acme.speclab.shared.Role;
import java.util.List;
import java.util.Optional;

public interface Personas {
    Optional<PersonaView> find(String id);
    List<PersonaView> all();
    /** Creates the persona unless one with this id already exists. */
    void provisionIfAbsent(String id, String name, Role role, String avatarColor);
    boolean pseudonymize(String id);
}
