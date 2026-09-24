package de.acme.speclab.workshop.application;

import de.acme.speclab.integration.CodeWiki;
import de.acme.speclab.integration.WikiPage;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class WikiContextService {
    private final CodeWiki wiki;
    public WikiContextService(CodeWiki wiki) { this.wiki = wiki; }

    /** Bindestriche im Titel werden vor der Suche durch Leerzeichen ersetzt: die
     * Volltextsuche (websearch_to_tsquery) verknüpft die Teile eines Bindestrich-
     * Kompositums (z. B. "Payment-Retry") sonst über die strikte Phrasen-Distanz
     * "<->" statt sie als eigene ODER-Suchbegriffe zu behandeln, wodurch echte
     * Treffer verloren gingen (gleiches Problem wie in TicketQueryService, Task 7). */
    public List<WikiPage> pagesFor(String title, String lastAnswer) {
        String sanitizedTitle = title == null ? "" : title.replace('-', ' ');
        return wiki.search(sanitizedTitle + " " + (lastAnswer == null ? "" : lastAnswer), "dev", 3);
    }
}
