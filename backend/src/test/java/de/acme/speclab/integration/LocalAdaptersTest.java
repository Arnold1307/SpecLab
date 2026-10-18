package de.acme.speclab.integration;

import de.acme.speclab.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class LocalAdaptersTest {
    @Autowired TicketSystem tickets;
    @Autowired CodeWiki wiki;
    @Autowired CodeRepository repo;

    @Test
    void listsOpenUnlinkedTicketsFilteredAndSearched() {
        assertThat(tickets.listOpen(null, null, null)).hasSize(6);
        assertThat(tickets.listOpen("Story", "HIGH", null)).extracting(TicketView::key).containsExactly("PROJ-347");
        assertThat(tickets.listOpen(null, null, "sms")).extracting(TicketView::key).containsExactly("PROJ-381");
        tickets.link("PROJ-347");
        assertThat(tickets.listOpen(null, null, null)).hasSize(5);
    }

    @Test
    void createsTicketWithNextKeyAndUpdatesStatus() {
        TicketView t = tickets.create(new TicketDraft("Neues Ticket", "Story", "LOW", "Beschreibung"));
        assertThat(t.key()).isEqualTo("PROJ-385");
        tickets.updateStatus(t.key(), "In Progress");
        assertThat(tickets.get(t.key()).orElseThrow().status()).isEqualTo("In Progress");
    }

    @Test
    void wikiSearchFindsGermanWordFormsPerBranch() {
        List<WikiPage> hits = wiki.search("Zahlungen erneut versuchen Circuit Breaker", "dev", 3);
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).path()).isEqualTo("openwiki/payment.md");
        assertThat(hits.get(0).ref()).isEqualTo("openwiki/payment.md@a3f9c2");
        assertThat(wiki.exists("openwiki/payment.md@a3f9c2")).isTrue();
        assertThat(wiki.exists("openwiki/erfunden.md@000000")).isFalse();
    }

    @Test
    void wikiSearchWithEmptyQueryReturnsNothingInsteadOfFailing() {
        assertThat(wiki.search("   ", "dev", 3)).isEmpty();
    }

    @Test
    void opensAndMergesMergeRequests() {
        MergeRequestRef mr = repo.openMergeRequest("add-payment-retry", "Spec: Payment-Retry",
                List.of(new RepoFile("openspec/changes/add-payment-retry/proposal.md", "# x")));
        assertThat(mr.label()).isEqualTo("!482");
        repo.merge(mr.iid());
        assertThat(repo.listBranches()).contains("main", "dev");
    }
}
