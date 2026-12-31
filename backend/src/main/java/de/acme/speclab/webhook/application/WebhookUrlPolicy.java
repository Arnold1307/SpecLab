package de.acme.speclab.webhook.application;

import de.acme.speclab.shared.DomainRuleViolation;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Schutz gegen SSRF: Ziel-URLs müssen https sein und dürfen nicht auf interne Adressen zeigen.
 * Die Prüfung läuft bei der Anlage und erneut vor jedem Versand (DNS kann sich ändern).
 * Ein DNS-Rebinding zwischen Prüfung und Verbindung ist damit nicht vollständig ausgeschlossen;
 * der Versand folgt keinen Weiterleitungen.
 */
public final class WebhookUrlPolicy {

    private final boolean allowHttp;
    private final boolean allowPrivateTargets;

    public WebhookUrlPolicy(boolean allowHttp, boolean allowPrivateTargets) {
        this.allowHttp = allowHttp;
        this.allowPrivateTargets = allowPrivateTargets;
    }

    /** Ein DNS-Fehler beim Prüfen: vorübergehend, der Versand wird wiederholt statt verworfen. */
    public static final class UnresolvableTargetException extends DomainRuleViolation {
        public UnresolvableTargetException(String message, Throwable cause) { super(message, cause); }
    }

    /** Liefert die geprüfte URI oder wirft {@link DomainRuleViolation} mit einer Begründung. */
    public URI validate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new DomainRuleViolation("Ziel-URL fehlt.");
        }
        URI uri;
        try {
            uri = new URI(raw.strip());
        } catch (URISyntaxException e) {
            throw new DomainRuleViolation("Ziel-URL ist ungültig.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        boolean schemeOk = "https".equals(scheme) || (allowHttp && "http".equals(scheme));
        if (!schemeOk) {
            throw new DomainRuleViolation("Ziel-URL muss https verwenden.");
        }
        if (uri.getUserInfo() != null) {
            throw new DomainRuleViolation("Ziel-URL darf keine Zugangsdaten enthalten.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new DomainRuleViolation("Ziel-URL braucht einen Host.");
        }
        if (!allowPrivateTargets) {
            InetAddress[] addresses;
            try {
                addresses = InetAddress.getAllByName(host);
            } catch (UnknownHostException e) {
                throw new UnresolvableTargetException("Der Host der Ziel-URL kann nicht aufgelöst werden.", e);
            }
            for (InetAddress address : addresses) {
                if (isInternal(address)) {
                    throw new DomainRuleViolation("Ziel-URL zeigt auf eine interne Adresse.");
                }
            }
        }
        return uri;
    }

    static boolean isInternal(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        // IPv6 Unique Local Address fc00::/7 (isSiteLocalAddress deckt nur das veraltete fec0::/10 ab).
        byte[] raw = address.getAddress();
        return raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
    }
}
