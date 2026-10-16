package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.persona.domain.Persona;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

// Read access to personas for approver checks. The persona module exposes its domain package as a named interface.
@Repository
public interface WorkflowPersonaRepository extends JpaRepository<Persona, String> {
}
