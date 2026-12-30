package de.acme.speclab.release;

import java.util.Optional;
import java.util.UUID;

public interface Releases {
    Optional<ReleaseSummary> traceSummary(UUID workItemId);
}
