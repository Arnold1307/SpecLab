package de.acme.speclab.feature.application;

import de.acme.speclab.integration.CodeWiki;
import de.acme.speclab.integration.WikiPage;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.Optional;

@Service
public class TicketQueryService {
    private final CodeWiki wiki;
    public TicketQueryService(CodeWiki wiki) { this.wiki = wiki; }

    /** Wichtigste Wiki-Seite zum Ticket (Suchbegriffe: Titel, sonst Modul-Hinweis).
     * Bindestriche im Titel werden vor der Suche durch Leerzeichen ersetzt: die
     * Volltextsuche (websearch_to_tsquery) verknüpft die Teile eines Bindestrich-
     * Kompositums (z. B. "Payment-Retry") sonst über die strikte Phrasen-Distanz
     * "<->" statt sie als eigene ODER-Suchbegriffe zu behandeln, wodurch echte
     * Treffer verloren gingen. Titel und Modul-Hinweis werden nicht in einer
     * gemeinsamen Anfrage kombiniert: der (oft nur grob verwandte) Modul-Hinweis
     * würde sonst als zusätzlicher Treffer-Term das Ranking zugunsten einer nur
     * beiläufig passenden Seite verzerren; der Modul-Hinweis dient nur als
     * Fallback, wenn der Titel keine Seite findet. */
    public Optional<WikiPage> hintFor(String moduleHint, String title) {
        String sanitizedTitle = title == null ? "" : title.replace('-', ' ');
        List<WikiPage> byTitle = wiki.search(sanitizedTitle, "dev", 1);
        if (!byTitle.isEmpty()) return Optional.of(byTitle.get(0));
        if (moduleHint == null || moduleHint.isBlank()) return Optional.empty();
        return wiki.search(moduleHint, "dev", 1).stream().findFirst();
    }

    public static String excerpt(String markdown) {
        String plain = markdown.replaceAll("[#`*_>]", "").replaceAll("\\s+", " ").trim();
        return plain.length() <= 180 ? plain : plain.substring(0, 177) + "…";
    }
}
