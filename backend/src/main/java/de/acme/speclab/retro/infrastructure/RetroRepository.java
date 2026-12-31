package de.acme.speclab.retro.infrastructure;

import de.acme.speclab.retro.domain.Retro;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RetroRepository extends JpaRepository<Retro, UUID> {
    List<Retro> findByWorkItemIdOrderByCreatedAtDesc(UUID workItemId);
}
