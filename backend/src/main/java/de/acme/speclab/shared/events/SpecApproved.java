package de.acme.speclab.shared.events;
import java.util.UUID;
/**
 * @param approvedBy persona id of the person whose decision completed the approval (AK-2 of WS-25)
 */
public record SpecApproved(UUID workItemId, UUID specVersionId, String approvedBy) {}
