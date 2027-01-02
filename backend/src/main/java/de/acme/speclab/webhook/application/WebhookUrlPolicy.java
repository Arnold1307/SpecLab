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
        if (raw.length == 4) {
            return isReservedV4(raw, 0);
        }
        return (raw[0] & 0xfe) == 0xfc || (isNat64(raw) && isInternalV4(raw, 12));
    }

    /**
     * Nicht öffentliche IPv4-Bereiche, die {@link InetAddress} nicht kennt: 0.0.0.0/8, 100.64.0.0/10
     * (Provider-NAT, auch Metadaten-Adressen mancher Clouds), 198.18.0.0/15 (Messnetze) und 240.0.0.0/4.
     */
    private static boolean isReservedV4(byte[] raw, int at) {
        int a = raw[at] & 0xff;
        int b = raw[at + 1] & 0xff;
        return a == 0 || (a == 100 && (b & 0xc0) == 64) || (a == 198 && (b & 0xfe) == 18) || a >= 240;
    }

    /** NAT64 (64:ff9b::/96): die letzten vier Bytes sind die eigentliche IPv4-Zieladresse. */
    private static boolean isNat64(byte[] raw) {
        if (raw[0] != 0x00 || raw[1] != 0x64 || (raw[2] & 0xff) != 0xff || (raw[3] & 0xff) != 0x9b) {
            return false;
        }
        for (int i = 4; i < 12; i++) {
            if (raw[i] != 0) return false;
        }
        return true;
    }

    private static boolean isInternalV4(byte[] raw, int at) {
        try {
            return isInternal(InetAddress.getByAddress(java.util.Arrays.copyOfRange(raw, at, at + 4)));
        } catch (UnknownHostException e) {
            return true;
        }
    }
}
