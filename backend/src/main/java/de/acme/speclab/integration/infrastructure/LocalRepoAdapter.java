package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.*;
import de.acme.speclab.shared.JsonListConverter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class LocalRepoAdapter implements CodeRepository {
    private final JdbcClient jdbc;
    private final JsonListConverter json = new JsonListConverter();
    public LocalRepoAdapter(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public MergeRequestRef openMergeRequest(String changeName, String title, List<RepoFile> files) {
        int iid = jdbc.sql("SELECT nextval('local_mr_seq')").query(Integer.class).single();
        jdbc.sql("INSERT INTO local_merge_request(iid, title, source_branch, target_branch, state, files, created_at)"
                        + " VALUES (:i, :t, :s, 'dev', 'opened', :f::jsonb, :c)")
                .param("i", iid).param("t", title).param("s", "spec/" + changeName)
                .param("f", json.convertToDatabaseColumn(files.stream().map(RepoFile::path).toList()))
                .param("c", Timestamp.from(Instant.now())).update();
        return new MergeRequestRef(iid, "https://gitlab.acme.internal/proj/app/-/merge_requests/" + iid);
    }

    @Override
    public void merge(int iid) {
        jdbc.sql("UPDATE local_merge_request SET state = 'merged' WHERE iid = :i").param("i", iid).update();
    }

    @Override
    public List<String> listBranches() {
        return List.of("main", "dev", "feature/PROJ-368-passkey", "release/4.3.0");
    }

    @Override
    public Map<String, String> searchCodebase(String query) {
        String lower = query == null ? "" : query.toLowerCase();
        Map<String, String> results = new LinkedHashMap<>();

        if (lower.contains("payment") || lower.contains("zahlung") || lower.contains("retry")) {
            results.put("Payment.java:L12-45", """
                public class Payment {
                    private static final int MAX_RETRIES = 3;
                    private static final long RETRY_DELAY_MS = 1000;

                    public PaymentResult processWithRetry(PaymentRequest req) {
                        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
                            try {
                                return gateway.charge(req);
                            } catch (TransientException e) {
                                if (attempt == MAX_RETRIES) throw e;
                                sleep(RETRY_DELAY_MS * attempt);
                            }
                        }
                        throw new PaymentFailedException();
                    }
                }
                """);
            results.put("PaymentConfig.yml:L8-15", """
                payment:
                  gateway: stripe-prod
                  timeout_ms: 5000
                  retry_enabled: true
                """);
        } else if (lower.contains("auth") || lower.contains("login") || lower.contains("token") || lower.contains("passkey")) {
            results.put("AuthService.java:L20-50", """
                @Service
                public class AuthService {
                    @Autowired private JwtTokenProvider tokens;

                    public AuthToken authenticate(String username, String password) {
                        var user = users.findByUsername(username)
                            .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));
                        if (!encoder.matches(password, user.getPasswordHash())) {
                            throw new UnauthorizedException("Invalid credentials");
                        }
                        return tokens.generate(user.getId(), Duration.ofHours(8));
                    }
                }
                """);
        } else {
            results.put("Architecture.md:L1-20", """
                # System Architecture
                - Core modules: Payment, Auth, Inventory, Notification
                - Database: PostgreSQL 17 with Flyway migrations
                - API: REST over HTTPS, JSON payloads
                """);
        }

        return results;
    }
}
