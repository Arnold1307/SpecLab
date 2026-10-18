package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.CodeWiki;
import de.acme.speclab.integration.WikiPage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Optional;

@Component
class LocalWikiAdapter implements CodeWiki {
    private static final String COLS = "path, branch, title, content_md, commit_hash, updated_at";
    private final JdbcClient jdbc;
    LocalWikiAdapter(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public List<WikiPage> search(String query, String branch, int limit) {
        if (query == null || query.isBlank()) return List.of();
        // OR-Verknüpfung der Wörter, damit Fragen in ganzen Sätzen Treffer liefern
        String orQuery = String.join(" or ", query.trim().split("\\s+"));
        return jdbc.sql("SELECT " + COLS + " FROM local_wiki_page"
                        + " WHERE branch = :b AND search_vector @@ websearch_to_tsquery('german', :q)"
                        + " ORDER BY ts_rank(search_vector, websearch_to_tsquery('german', :q)) DESC LIMIT :l")
                .param("b", branch == null ? "dev" : branch).param("q", orQuery).param("l", limit)
                .query(WikiPage.class).list();
    }

    @Override
    public Optional<WikiPage> get(String path, String branch) {
        return jdbc.sql("SELECT " + COLS + " FROM local_wiki_page WHERE path = :p AND branch = :b")
                .param("p", path).param("b", branch).query(WikiPage.class).optional();
    }

    @Override
    public boolean exists(String ref) {
        int at = ref == null ? -1 : ref.lastIndexOf('@');
        if (at <= 0) return false;
        return jdbc.sql("SELECT count(*) FROM local_wiki_page WHERE path = :p AND commit_hash = :c")
                .param("p", ref.substring(0, at)).param("c", ref.substring(at + 1))
                .query(Integer.class).single() > 0;
    }
}
