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

    // Sends the notification to every persona behind the given stage roles, on every channel the stage
    // declares. Deliveries that were already recorded for this stage entry are skipped. Returns the number
    // of new deliveries. Roles without a persona mapping are logged and skipped, never broadcast.
    @Transactional
    public int notifyOnce(WorkflowInstance instance, WorkflowStage stage, NotificationKind kind,
                          List<String> roles, TriggeredBy triggeredBy, Instant now) {
        var channels = channelsOf(stage);
        if (channels.isEmpty() || roles == null || roles.isEmpty()) {
            return 0;
        }
        Set<String> delivered = deliveredKeys(instance.getId());
        int count = 0;
        for (String role : roles) {
            List<Persona> recipients = personasFor(role);
            for (String channel : channels) {
                for (Persona persona : recipients) {
                    String key = key(kind, stage, instance, channel, persona.getId());
                    if (!delivered.add(key)) {
                        continue;
                    }
                    if (CHANNEL_EMAIL.equals(channel)) {
                        emailChannel.send(new NotificationChannel.OutboundNotification(channel, persona.getId(),
                                kind + " for stage " + stage.getId(),
                                "Workflow instance " + instance.getId() + " is in stage " + stage.getId() + "."));
                    }
                    events.save(new WorkflowEvent(null, instance.getId(), EVENT_NOTIFICATION_SENT,
                            stage.getId(), null, triggeredBy,
                            detailsJson(kind, stage, instance, channel, persona.getId()), now));
                    count++;
                }
            }
        }
        return count;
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
        if (personaRole == null) {
            log.warn("No persona mapping for role '{}'; notification not delivered (known limit)", role);
            return List.of();
        }
        var found = personas.findByRole(personaRole);
        if (found.isEmpty()) {
            log.warn("No persona with role {} for '{}'; notification not delivered", personaRole, role);
        }
        return found;
    }

    private Set<String> deliveredKeys(UUID instanceId) {
        var keys = new HashSet<String>();
        for (WorkflowEvent event : events.findByWorkflowInstanceIdOrderByCreatedAtDesc(instanceId)) {
            if (!EVENT_NOTIFICATION_SENT.equals(event.getEventType()) || event.getDetails() == null) {
                continue;
            }
            Map<?, ?> details = JSON.readValue(event.getDetails(), Map.class);
            keys.add(String.join("|", String.valueOf(details.get("kind")), String.valueOf(details.get("stage")),
                    String.valueOf(details.get("stageEnteredAt")), String.valueOf(details.get("channel")),
                    String.valueOf(details.get("recipient"))));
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
