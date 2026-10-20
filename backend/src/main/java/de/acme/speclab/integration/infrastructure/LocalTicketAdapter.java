package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

@Component
@ConditionalOnProperty(prefix = "speclab.jira", name = "enabled", havingValue = "false", matchIfMissing = true)
class LocalTicketAdapter implements TicketSystem {
    private static final String COLS = "key, title, type, priority, status, description, linked, module_hint";
    private final JdbcClient jdbc;
    LocalTicketAdapter(JdbcClient jdbc) { this.jdbc = jdbc; }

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
    @Transactional
    public TicketView create(TicketDraft d) {
        long n = jdbc.sql("SELECT nextval('local_ticket_seq')").query(Long.class).single();
        String key = "PROJ-" + n;
        jdbc.sql("INSERT INTO local_ticket(key, title, type, priority, status, description) "
                        + "VALUES (:k, :t, :ty, :p, 'To Do', :d)")
                .param("k", key).param("t", d.title()).param("ty", d.type())
                .param("p", d.priority()).param("d", d.description()).update();
        return get(key).orElseThrow();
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
    public Optional<TicketView> findByMarker(String marker) {
        return jdbc.sql("SELECT " + COLS + " FROM local_ticket WHERE description LIKE :m ORDER BY key LIMIT 1")
                .param("m", "%" + marker + "%").query(TicketView.class).optional();
    }

    @Override
    @Transactional
    public TicketView update(String key, TicketDraft d) {
        jdbc.sql("UPDATE local_ticket SET title = :t, description = :d WHERE key = :k")
                .param("t", d.title()).param("d", d.description()).param("k", key).update();
        return get(key).orElseThrow();
    }
}
