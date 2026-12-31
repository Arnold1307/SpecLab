package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.LocalTickets;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Component
class LocalTicketStore implements LocalTickets {
    private static final String COLS = "key, title, type, priority, status, description, linked, module_hint";
    private final JdbcClient jdbc;
    LocalTicketStore(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<TicketView> findByMarker(String marker) {
        return jdbc.sql("SELECT " + COLS + " FROM local_ticket WHERE description LIKE :m ORDER BY key LIMIT 1")
                .param("m", "%" + marker + "%").query(TicketView.class).optional();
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
    @Transactional
    public TicketView update(String key, TicketDraft d) {
        jdbc.sql("UPDATE local_ticket SET title = :t, description = :d WHERE key = :k")
                .param("t", d.title()).param("d", d.description()).param("k", key).update();
        return get(key).orElseThrow();
    }

    @Override
    @Transactional
    public void setStatus(String key, String status) {
        jdbc.sql("UPDATE local_ticket SET status = :s WHERE key = :k").param("s", status).param("k", key).update();
    }

    private Optional<TicketView> get(String key) {
        return jdbc.sql("SELECT " + COLS + " FROM local_ticket WHERE key = :k")
                .param("k", key).query(TicketView.class).optional();
    }
}
