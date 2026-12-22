# Sicherheit

## Sicherheitslücke melden

Bitte melde Sicherheitslücken nicht öffentlich als Issue. Nutze stattdessen die private Meldung über GitHub: Reiter **Security** → **Report a vulnerability**. Wir prüfen die Meldung und antworten so schnell wie möglich.

## Was du melden solltest

- Umgehung der Anmeldung, der Rollen oder der Freigabe-Regeln
- Zugriff auf fremde Projekte oder Daten
- Injection (SQL, Script, Header), CSRF-Umgehung
- Offengelegte Geheimnisse oder Standard-Zugangsdaten im Live-Betrieb

## Betrieb

- Im Live-Betrieb keine Demo-Profile (`golden-path`) und keine Demo-Passwörter verwenden.
- `SPECLAB_DB_PASSWORD` ist Pflicht. Die Anwendung startet ohne dieses Passwort nicht.
- Session- und XSRF-Cookies tragen `Secure`; der Betrieb läuft nur über HTTPS (`SPECLAB_SECURE_COOKIES=true`, Standard).
