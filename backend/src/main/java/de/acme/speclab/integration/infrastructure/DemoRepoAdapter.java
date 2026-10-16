package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.*;
import de.acme.speclab.shared.JsonListConverter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;

@Component
class DemoRepoAdapter implements CodeRepository {
    private final JdbcClient jdbc;
    private final JsonListConverter json = new JsonListConverter();
    DemoRepoAdapter(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public MergeRequestRef openMergeRequest(String changeName, String title, List<RepoFile> files) {
        int iid = jdbc.sql("SELECT nextval('demo_mr_seq')").query(Integer.class).single();
        jdbc.sql("INSERT INTO demo_merge_request(iid, title, source_branch, target_branch, state, files, created_at)"
                        + " VALUES (:i, :t, :s, 'dev', 'opened', :f::jsonb, :c)")
                .param("i", iid).param("t", title).param("s", "spec/" + changeName)
                .param("f", json.convertToDatabaseColumn(files.stream().map(RepoFile::path).toList()))
                .param("c", Timestamp.from(Instant.now())).update();
        return new MergeRequestRef(iid, "https://gitlab.acme.internal/proj/app/-/merge_requests/" + iid);
    }

    @Override
    public void merge(int iid) {
        jdbc.sql("UPDATE demo_merge_request SET state = 'merged' WHERE iid = :i").param("i", iid).update();
    }

    @Override
    public List<String> listBranches() {
        return List.of("main", "dev", "feature/PROJ-368-passkey", "release/4.3.0");
    }
}
