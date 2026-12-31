package de.acme.speclab.feature.infrastructure;

import de.acme.speclab.feature.domain.StageLabel;
import de.acme.speclab.shared.Stage;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StageLabelRepository extends JpaRepository<StageLabel, UUID> {
    List<StageLabel> findByProjectId(UUID projectId);
    Optional<StageLabel> findByProjectIdAndStage(UUID projectId, Stage stage);
}
