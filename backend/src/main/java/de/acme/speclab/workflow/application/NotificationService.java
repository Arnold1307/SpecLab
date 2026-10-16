package de.acme.speclab.workflow.application;

import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.shared.Role;
import de.acme.speclab.workflow.domain.WorkflowEvent;
import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.domain.WorkflowStage;
import de.acme.speclab.workflow.infrastructure.WorkflowEventRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowPersonaRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

// Delivers timeout notifications (spec 8.2). Sending is not a state change: this service never touches
// current_stage, never publishes WorkflowStageChanged and never moves the rejection pause.
// Every delivery is recorded as a NotificationSent event. The event trail is also the de-duplication
// ledger: one delivery per (kind, stage entry, channel, recipient).
@Service
public class NotificationService {

    static final String EVENT_NOTIFICATION_SENT = "NotificationSent";
    static final String EVENT_ESCALATION_SKIPPED = "EscalationSkipped";
    private static final String SKIPPED = "skipped";
    static final String CHANNEL_IN_APP = "in-app";
    static final String CHANNEL_EMAIL = "email";

    // Inverse of ApprovalService.APPROVER_ROLE_BY_PERSONA_ROLE: a stage role resolves to the persona role
    // that is allowed to act for it. Fail-closed: a role without a mapping resolves to nobody.
    private static final Map<String, Role> PERSONA_ROLE_BY_APPROVER_ROLE =
            ApprovalService.APPROVER_ROLE_BY_PERSONA_ROLE.entrySet().stream()
                    .collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, Map.Entry::getKey));

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final WorkflowEventRepository events;
    private final WorkflowPersonaRepository personas;
    private final NotificationChannel emailChannel;

    public NotificationService(WorkflowEventRepository events, WorkflowPersonaRepository personas,
                               NotificationChannel emailChannel) {
        this.events = events;
        this.personas = personas;
        this.emailChannel = emailChannel;
    }

    public int notifyOnce(WorkflowInstance instance, WorkflowStage stage, NotificationKind kind,
                          List<String> roles, TriggeredBy triggeredBy, Instant now) {
        return notifyOnce(instance, stage, kind, roles, Set.of(), triggeredBy, now);
    }

    // Sends the notification to every persona behind the given stage roles, on every channel the stage
    // declares. Personas in excludedPersonaIds are not notified. Deliveries already recorded for this stage
    // entry are skipped. Returns the number of new deliveries. A role with no persona mapping (or no persona
    // at all) is recorded once per stage entry as an EscalationSkipped event and logged; it is never broadcast.
    // The event row is written before the email is sent, in the same transaction.
    @Transactional
    public int notifyOnce(WorkflowInstance instance, WorkflowStage stage, NotificationKind kind,
                          List<String> roles, Set<String> excludedPersonaIds, TriggeredBy triggeredBy, Instant now) {
        var channels = channelsOf(stage);
        if (channels.isEmpty() || roles == null || roles.isEmpty()) {
            return 0;
        }
        Set<String> delivered = deliveredKeys(instance.getId());
        int count = 0;
        for (String role : roles) {
            List<Persona> recipients = personasFor(role);
            if (recipients.isEmpty()) {
                recordSkip(instance, stage, kind, role, triggeredBy, now, delivered);
                continue;
            }
            for (String channel : channels) {
                for (Persona persona : recipients) {
                    if (excludedPersonaIds.contains(persona.getId())) {
                        continue;
                    }
                    String key = key(kind, stage, instance, channel, persona.getId());
                    if (!delivered.add(key)) {
                        continue;
                    }
                    events.save(new WorkflowEvent(null, instance.getId(), EVENT_NOTIFICATION_SENT,
                            stage.getId(), null, triggeredBy,
                            detailsJson(kind, stage, instance, channel, persona.getId()), now));
                    if (CHANNEL_EMAIL.equals(channel)) {
                        emailChannel.send(new NotificationChannel.OutboundNotification(channel, persona.getId(),
                                kind + " for stage " + stage.getId(),
                                "Workflow instance " + instance.getId() + " is in stage " + stage.getId() + "."));
                    }
                    count++;
                }
            }
        }
        return count;
    }

    private void recordSkip(WorkflowInstance instance, WorkflowStage stage, NotificationKind kind, String role,
                            TriggeredBy triggeredBy, Instant now, Set<String> delivered) {
        String key = String.join("|", kind.name(), stage.getId(), instance.getStageEnteredAt().toString(),
                SKIPPED, role);
        if (!delivered.add(key)) {
            return;
        }
        log.warn("{} for role '{}' in stage '{}' not delivered: no persona mapping (known limit)",
                kind, role, stage.getId());
        var details = new LinkedHashMap<String, Object>();
        details.put("kind", kind.name());
        details.put("stage", stage.getId());
        details.put("stageEnteredAt", instance.getStageEnteredAt().toString());
        details.put("role", role);
        details.put("reason", "no persona mapping");
        events.save(new WorkflowEvent(null, instance.getId(), EVENT_ESCALATION_SKIPPED, stage.getId(), null,
                triggeredBy, JSON.writeValueAsString(details), now));
    }

    private List<String> channelsOf(WorkflowStage stage) {
        if (stage.getNotifications() == null) {
            return List.of();
        }
        return stage.getNotifications().stream().filter(channel -> {
            if (CHANNEL_IN_APP.equals(channel) || CHANNEL_EMAIL.equals(channel)) {
                return true;
            }
            log.warn("Stage '{}' names unknown notification channel '{}'; skipped", stage.getId(), channel);
            return false;
        }).toList();
    }

    private List<Persona> personasFor(String role) {
        Role personaRole = PERSONA_ROLE_BY_APPROVER_ROLE.get(role);
        return personaRole == null ? List.of() : personas.findByRole(personaRole);
    }

    // Keys of every delivery and skip already recorded for this instance (the de-duplication ledger).
    private Set<String> deliveredKeys(UUID instanceId) {
        var keys = new HashSet<String>();
        for (WorkflowEvent event : events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId)) {
            if (event.getDetails() == null) {
                continue;
            }
            boolean sent = EVENT_NOTIFICATION_SENT.equals(event.getEventType());
            boolean skipped = EVENT_ESCALATION_SKIPPED.equals(event.getEventType());
            if (!sent && !skipped) {
                continue;
            }
            Map<?, ?> details = JSON.readValue(event.getDetails(), Map.class);
            String kind = String.valueOf(details.get("kind"));
            String stage = String.valueOf(details.get("stage"));
            String entered = String.valueOf(details.get("stageEnteredAt"));
            if (sent) {
                keys.add(String.join("|", kind, stage, entered, String.valueOf(details.get("channel")),
                        String.valueOf(details.get("recipient"))));
            } else {
                keys.add(String.join("|", kind, stage, entered, SKIPPED, String.valueOf(details.get("role"))));
            }
        }
        return keys;
    }

    private static String key(NotificationKind kind, WorkflowStage stage, WorkflowInstance instance,
                              String channel, String recipient) {
        return String.join("|", kind.name(), stage.getId(), instance.getStageEnteredAt().toString(), channel,
                recipient);
    }

    private static String detailsJson(NotificationKind kind, WorkflowStage stage, WorkflowInstance instance,
                                      String channel, String recipient) {
        var details = new LinkedHashMap<String, Object>();
        details.put("kind", kind.name());
        details.put("stage", stage.getId());
        details.put("stageEnteredAt", instance.getStageEnteredAt().toString());
        details.put("channel", channel);
        details.put("recipient", recipient);
        return JSON.writeValueAsString(details);
    }
}
