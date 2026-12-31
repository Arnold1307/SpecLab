package de.acme.speclab.feature.application;

import de.acme.speclab.feature.StageLabels;
import de.acme.speclab.feature.domain.StageLabel;
import de.acme.speclab.feature.infrastructure.StageLabelRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class StageLabelService implements StageLabels {
    static final int MAX_LENGTH = 40;

    private final StageLabelRepository repo;

    public StageLabelService(StageLabelRepository repo) {
        this.repo = repo;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Stage, String> labelsFor(UUID projectId) {
        Map<Stage, String> labels = new EnumMap<>(StageLabels.DEFAULTS);
        if (projectId == null) return labels;
        for (StageLabel custom : repo.findByProjectId(projectId)) {
            labels.put(custom.getStage(), custom.getLabel());
        }
        return labels;
    }

    @Override
    public void rename(UUID projectId, Stage stage, String label) {
        if (!StageLabels.BOARD_STAGES.contains(stage)) {
            throw new DomainRuleViolation("Diese Phase hat auf dem Board keine Spalte.");
        }
        String trimmed = label == null ? "" : label.trim();
        if (trimmed.length() > MAX_LENGTH) throw new DomainRuleViolation("Höchstens " + MAX_LENGTH + " Zeichen.");
        var existing = repo.findByProjectIdAndStage(projectId, stage);
        if (trimmed.isEmpty()) {
            existing.ifPresent(repo::delete);
            return;
        }
        if (existing.isPresent()) existing.get().rename(trimmed);
        else repo.save(new StageLabel(projectId, stage, trimmed));
    }
}
