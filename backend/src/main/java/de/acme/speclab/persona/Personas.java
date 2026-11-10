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
    /** Returns the persona with this e-mail (case-insensitive) or creates a new one with the given name and role. */
    PersonaView registerMember(String name, String email, Role role);
    Optional<String> emailOf(String id);
}
