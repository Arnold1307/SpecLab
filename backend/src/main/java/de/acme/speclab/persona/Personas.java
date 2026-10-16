package de.acme.speclab.persona;

import java.util.List;
import java.util.Optional;

public interface Personas {
    Optional<PersonaView> find(String id);
    List<PersonaView> all();
}
