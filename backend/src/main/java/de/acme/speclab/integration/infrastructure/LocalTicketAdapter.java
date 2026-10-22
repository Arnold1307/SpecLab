package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "false", matchIfMissing = true)
class LocalTicketAdapter implements TicketSystem {
    private static final String COLS = "key, title, type, priority, status, description, linked, module_hint";
    private final JdbcClient jdbc;
    private final LocalTickets store;
    LocalTicketAdapter(JdbcClient jdbc, LocalTickets store) { this.jdbc = jdbc; this.store = store; }

    @Override
    public List<TicketView> listOpen(String type, String priority, String query) {
        String q = query == null || query.isBlank() ? null : "%" + query.trim().toLowerCase() + "%";
        return jdbc.sql("SELECT " + COLS + " FROM local_ticket WHERE linked = false AND status = 'To Do'"
                        + " AND (:type::text IS NULL OR type = :type)"
                        + " AND (:prio::text IS NULL OR priority = :prio)"
                        + " AND (:q::text IS NULL OR lower(title || ' ' || description || ' ' || key) LIKE :q)"
                        + " ORDER BY CASE priority WHEN 'HIGH' THEN 0 WHEN 'MEDIUM' THEN 1 ELSE 2 END, key")
                .param("type", type).param("prio", priority).param("q", q)
                .query(TicketView.class).list();
    }

    @Override
    public Optional<TicketView> get(String key) {
        return jdbc.sql("SELECT " + COLS + " FROM local_ticket WHERE key = :k")
                .param("k", key).query(TicketView.class).optional();
    }

    @Override
    public TicketView create(TicketDraft d) {
        return store.create(d);
    }

    @Override
    public void updateStatus(String key, String status) {
        jdbc.sql("UPDATE local_ticket SET status = :s WHERE key = :k").param("s", status).param("k", key).update();
    }

    @Override
    public void link(String key) {
        jdbc.sql("UPDATE local_ticket SET linked = true WHERE key = :k").param("k", key).update();
    }

    @Override
    public void linkBlockedBy(String key, String blockedByKey) {
        jdbc.sql("INSERT INTO local_ticket_link(ticket_key, blocked_by_ticket_key) VALUES (:k, :b) ON CONFLICT DO NOTHING")
                .param("k", key).param("b", blockedByKey).update();
    }

    @Override
    public Optional<TicketView> findByMarker(String marker) {
        return store.findByMarker(marker);
    }

    @Override
    public TicketView update(String key, TicketDraft d) {
        return store.update(key, d);
    }
}
