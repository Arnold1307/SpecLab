package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.integration.TicketView;
import de.acme.speclab.shared.DomainRuleViolation;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.Set;
import java.util.stream.Collectors;

/** Jira Cloud adapter, active only when speclab.jira.enabled=true. */
@Component
@ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "true")
class JiraTicketSystem implements TicketSystem {

    private static final Pattern TICKET_KEY = Pattern.compile("^[A-Z][A-Z0-9]+-[0-9]+$");

    private final JiraClient jira;
    private final JdbcClient db;
    private final JiraSyncStateRepository syncState;

    JiraTicketSystem(JiraClient jira, JdbcClient db, JiraProperties props, JiraSyncStateRepository syncState) {
        this.syncState = syncState;
        this.jira = jira;
        this.db = db;
    }

    @Override
    public List<TicketView> listOpen(String type, String priority, String query) {
        Set<String> linked = linkedKeys();
        String q = query == null || query.isBlank() ? null : query.trim().toLowerCase();
        return jira.searchByJql("project = " + jira.projectKey() + " AND statusCategory != Done ORDER BY priority DESC, key", 50)
            .stream()
            .filter(i -> !linked.contains(i.key()))
            .filter(i -> type == null || type.equalsIgnoreCase(i.issueType()))
            .filter(i -> priority == null || priority.equalsIgnoreCase(i.priority()))
            .filter(i -> q == null || (i.key() + " " + i.summary()).toLowerCase().contains(q))
            .map(i -> view(i, false))
            .toList();
    }

    @Override
    public Optional<TicketView> get(String key) {
        // Malformed keys never reach Jira or the SQL/JQL that is built from them.
        if (!isTicketKey(key)) return Optional.empty();
        boolean linked = isLinked(key);
        return jira.getIssue(key).map(i -> view(i, linked));
    }

    @Override
    public TicketView create(TicketDraft draft) {
        if (draft == null || draft.title() == null || draft.title().isBlank() || draft.title().length() > 255
                || draft.type() == null || draft.type().isBlank() || draft.priority() == null || draft.priority().isBlank())
            throw new DomainRuleViolation("Ungueltiger Jira-Ticketentwurf.");
        String key = jira.createIssue(draft);
        return jira.getIssue(key).map(i -> view(i, false))
                .orElseThrow(() -> new JiraUnavailableException("Das erstellte Jira-Ticket konnte nicht geladen werden."));
    }

    @Override
    public void updateStatus(String key, String status) {
        try {
            writeStatus(key, status);
        } catch (JiraUnavailableException e) {
            syncState.recordOutboundError(e.getMessage()); // visible in GET /api/integrations/jira/status
            throw e;
        }
    }

    private void writeStatus(String key, String status) {
        // Idempotent: the feature and workflow paths may both send the same status. The second write is a no-op.
        if (jira.getIssue(key).map(JiraIssue::statusName).filter(status::equals).isPresent()) {
            return;
        }
        // Transitions are read per call; the poll interval keeps this cheap, so no cache.
        String transitionId = jira.transitions(key).stream()
            .filter(t -> t.toStatusName().equals(status))
            .map(JiraTransition::id)
            .findFirst()
            .orElseThrow(() -> new DomainRuleViolation(
                "Jira-Ticket " + key + " kann nicht in den Status '" + status + "' wechseln."));
        jira.transition(key, transitionId);
    }

    @Override
    public Optional<TicketView> findByMarker(String marker) {
        return Optional.empty(); // Jira-Anlage gibt es nicht; Marker-Suche nur lokal
    }

    @Override
    public TicketView update(String key, TicketDraft draft) {
        throw new DomainRuleViolation("Tickets werden in SpecLab nur verknüpft, nicht in Jira geändert.");
    }

    @Override
    public void link(String key) {
        if (!isTicketKey(key)) {
            throw new DomainRuleViolation("Ungültiger Ticket-Schlüssel. Erwartet wird etwas wie PROJ-123.");
        }
        int inserted = db.sql("INSERT INTO jira_link(ticket_key) VALUES (:k) ON CONFLICT DO NOTHING")
            .param("k", key).update();
        if (inserted == 0) {
            throw new DomainRuleViolation("Ticket " + key + " ist schon mit einem Feature verknüpft.");
        }
    }

    @Override
    public void linkBlockedBy(String key, String blockedByKey) {
        jira.linkBlockedBy(key, blockedByKey);
    }
    private boolean isLinked(String key) {
        return db.sql("SELECT count(*) FROM jira_link WHERE ticket_key = :k").param("k", key)
            .query(Long.class).single() > 0;
    }

    private Set<String> linkedKeys() {
        return db.sql("SELECT ticket_key FROM jira_link").query(String.class).list()
            .stream().collect(Collectors.toSet());
    }

    private static boolean isTicketKey(String key) {
        return key != null && TICKET_KEY.matcher(key).matches();
    }

    private static TicketView view(JiraIssue i, boolean linked) {
        return new TicketView(i.key(), i.summary(), i.issueType(), i.priority(), i.statusName(),
            i.description(), linked, null);
    }
}
