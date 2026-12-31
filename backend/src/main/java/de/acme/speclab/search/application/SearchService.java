package de.acme.speclab.search.application;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full-text search over accepted project knowledge and approved specs of one project. The caller must already
 * have passed the project access check; every query is restricted to that single project.
 */
@Service
@Transactional(readOnly = true)
public class SearchService {

    public static final int MAX_LIMIT = 50;
    /** Highlights are wrapped in [[ and ]] instead of HTML tags, so the UI renders them without raw HTML. */
    private static final String HEADLINE = "StartSel=[[,StopSel=]],MaxFragments=1,MaxWords=30,MinWords=10";

    private final JdbcClient jdbc;

    public SearchService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<SearchHit> search(UUID projectId, String query, int limit) {
        return search(projectId, query, null, limit);
    }

    public List<SearchHit> search(UUID projectId, String query, String type, int limit) {
        if (query == null || query.isBlank()) return List.of();
        int capped = Math.max(1, Math.min(limit, MAX_LIMIT));
        List<SearchHit> hits = new ArrayList<>();

        boolean includeKnowledge = type == null || type.isBlank() || "KNOWLEDGE".equalsIgnoreCase(type);
        boolean includeSpec = type == null || type.isBlank() || "SPEC".equalsIgnoreCase(type);

        if (includeKnowledge) {
            hits.addAll(knowledgeHits(projectId, query, capped));
        }
        if (includeSpec) {
            hits.addAll(specHits(projectId, query, capped));
        }
        return hits.stream().sorted(Comparator.comparingDouble(SearchHit::rank).reversed()).limit(capped).toList();
    }

    private List<SearchHit> knowledgeHits(UUID projectId, String query, int limit) {
        return jdbc.sql("""
                WITH q AS (SELECT websearch_to_tsquery('german', :query) AS query)
                SELECT k.id, k.title, k.kind,
                       ts_headline('german', k.content, q.query, '%s') AS snippet,
                       ts_rank(to_tsvector('german', k.title || ' ' || k.content), q.query) AS rank
                FROM knowledge_source k, q
                WHERE k.project_id = :projectId
                  AND k.status = 'ACCEPTED'
                  AND to_tsvector('german', k.title || ' ' || k.content) @@ q.query
                ORDER BY rank DESC
                LIMIT :limit
                """.formatted(HEADLINE))
                .param("query", query)
                .param("projectId", projectId)
                .param("limit", limit)
                .query((rs, row) -> new SearchHit("KNOWLEDGE", rs.getString("id"), rs.getString("title"),
                        rs.getString("snippet"), rs.getString("kind"), null, rs.getDouble("rank")))
                .list();
    }

    private List<SearchHit> specHits(UUID projectId, String query, int limit) {
        return jdbc.sql("""
                WITH q AS (SELECT websearch_to_tsquery('german', :query) AS query)
                SELECT sv.id, w.title, w.key, sv.version_no,
                       ts_headline('german', sv.why || ' ' || sv.what || ' ' || sv.design_md, q.query, '%s') AS snippet,
                       ts_rank(to_tsvector('german', sv.why || ' ' || sv.what || ' ' || sv.design_md), q.query) AS rank
                FROM spec_version sv
                JOIN work_item w ON w.id = sv.work_item_id, q
                WHERE w.project_id = :projectId
                  AND sv.status = 'APPROVED'
                  AND to_tsvector('german', sv.why || ' ' || sv.what || ' ' || sv.design_md) @@ q.query
                ORDER BY rank DESC
                LIMIT :limit
                """.formatted(HEADLINE))
                .param("query", query)
                .param("projectId", projectId)
                .param("limit", limit)
                .query((rs, row) -> new SearchHit("SPEC", rs.getString("id"), rs.getString("title"),
                        rs.getString("snippet"), "Spec " + rs.getString("key"), rs.getInt("version_no"),
                        rs.getDouble("rank")))
                .list();
    }

    /**
     * One hit. {@code source} is the knowledge kind or "Spec KEY", {@code versionNo} is set for specs only.
     * The snippet marks matches with [[ and ]].
     */
    public record SearchHit(String type, String id, String title, String snippet, String source, Integer versionNo,
                            double rank) {}
}
