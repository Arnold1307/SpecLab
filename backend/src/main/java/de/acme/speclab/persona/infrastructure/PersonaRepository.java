package de.acme.speclab.persona.infrastructure;

import de.acme.speclab.persona.domain.Persona;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonaRepository extends JpaRepository<Persona, String> {
    Optional<Persona> findFirstByEmailIgnoreCase(String email);
}
