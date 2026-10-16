package de.acme.speclab.workshop.infrastructure;

import de.acme.speclab.workshop.domain.AskCodeLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AskCodeLogRepository extends JpaRepository<AskCodeLog, UUID> {
    List<AskCodeLog> findBySpecVersionIdOrderByQueriedAtDesc(UUID specVersionId);
}
