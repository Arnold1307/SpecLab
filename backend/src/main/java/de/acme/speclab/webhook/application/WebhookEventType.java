package de.acme.speclab.webhook.application;

import java.util.List;

/** Ereignistypen, die ein Webhook abonnieren kann. Der Name ist der Vertrag nach außen. */
public final class WebhookEventType {
    public static final String WORK_ITEM_CREATED = "work-item.created";
    public static final String STAGE_CHANGED = "stage.changed";
    public static final String SPEC_SUBMITTED = "spec.submitted";
    public static final String SPEC_APPROVED = "spec.approved";
    public static final String SPEC_RELEASED = "spec.released";
    public static final String CHANGES_REQUESTED = "changes.requested";
    public static final String DECISIONS_CHANGED = "decisions.changed";

    public static final List<String> ALL = List.of(
            WORK_ITEM_CREATED, STAGE_CHANGED, SPEC_SUBMITTED, SPEC_APPROVED,
            SPEC_RELEASED, CHANGES_REQUESTED, DECISIONS_CHANGED);

    private WebhookEventType() {}
}
