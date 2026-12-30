package de.acme.speclab;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class SchemaTest {
    @Autowired JdbcClient jdbc;

    @Test
    void germanFullTextSearchWorksOnWikiPages() {
        jdbc.sql("""
            INSERT INTO local_wiki_page(path, branch, title, content_md, commit_hash, updated_at)
            VALUES ('x.md','dev','Zahlungen','Der Circuit Breaker schützt Zahlungsanbieter','abc1234', now())
            """).update();
        Integer hits = jdbc.sql("""
            SELECT count(*) FROM local_wiki_page
            WHERE search_vector @@ plainto_tsquery('german', 'Zahlungsanbieter schützt')
            """).query(Integer.class).single();
        assertThat(hits).isEqualTo(1);
    }
}
