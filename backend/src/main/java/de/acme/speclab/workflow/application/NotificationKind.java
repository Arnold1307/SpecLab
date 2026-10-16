package de.acme.speclab.workflow.application;

// Kind of notification. Stored in the details of each NotificationSent event. STAGE_ENTERED is sent on entry
// into a stage (spec 7). WARNING and ESCALATION are timeout notifications (spec 8.2).
public enum NotificationKind { STAGE_ENTERED, WARNING, ESCALATION }
