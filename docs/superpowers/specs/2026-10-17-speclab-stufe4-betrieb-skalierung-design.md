# SpecLab Stufe 4 — Betrieb & Skalierung im Unternehmen

**Datum:** 2026-10-17
**Status:** Entwurf zur Prüfung durch den Owner
**Übersicht:** [Enterprise-Adoption](./2026-10-17-speclab-stufe4-enterprise-adoption-design.md) · Welle 3 (Lieferkette und Secrets teilweise schon in Welle 1)

---

## 1. Problem

Stufe 3 Phase C hat SpecLab für den Laptop und eine einzelne VM betriebsfest gemacht (Compose, Healthchecks, Volume, CI). Ein Unternehmensbetrieb erwartet mehr:

- **Kubernetes/OpenShift** ist bei den meisten Kunden das Zielsystem; es gibt kein Helm-Chart und keine Manifeste.
- **Nur eine Instanz:** Sessions liegen schon in Postgres (Spring Session JDBC), aber der `WorkflowTimeoutJob` und Polling-Jobs (Phase D) gehen von genau einer Instanz aus. Der geplante Live-Kanal (Präsenz, Board-Aktualisierung; siehe Spec Zusammenarbeit) muss von Anfang an mehrinstanzfähig sein. Die heutigen SSE-Streams pro KI-Anfrage sind unkritisch, weil sie an einer Anfrage hängen.
- **Zugangsdaten zur Datenbank** stehen fest in `docker-compose.yml` und `application.yml` (`speclab`/`speclab`).
- **Beobachtbarkeit:** Actuator-Probes und Metriken sind da, aber kein Tracing, keine fachlichen Metriken und keine Alarmierungsvorschläge.
- **Lieferkette:** Keine SBOM, keine signierten Images, kein Schwachstellen-Scan in der CI. Einkauf und Security fragen das heute standardmäßig ab.
- **Abgeschottete Netze:** Manche Kunden betreiben ohne Internetzugang (Air-Gap) und mit eigenem KI-Endpunkt.
- **Upgrades:** Es gibt keinen beschriebenen Weg für Versionswechsel mit Datenmigration und Rücksprung.

## 2. Ziele

1. **Helm-Chart** (Kubernetes und OpenShift-kompatibel) als offizieller Betriebsweg; Compose bleibt für Demo und kleine Installationen.
2. **Mehrere Instanzen** ohne Funktionsverlust: SSE, geplante Jobs und Polling sind clusterfähig.
3. **Secrets** ausschließlich über Umgebung oder Secret-Store; keine festen Zugangsdaten mehr.
4. **Observability** mit OpenTelemetry (Traces, Metriken, Logs) und fachlichen Metriken.
5. **Sichere Lieferkette:** SBOM, Signatur, Schwachstellen-Scan, reproduzierbare Versionen.
6. **Air-Gap-Betrieb** mit internem KI-Endpunkt und ohne Internetabhängigkeit zur Laufzeit.
7. **Upgrade- und Backup-Leitfaden** mit getesteter Wiederherstellung.

## 3. Nicht-Ziele

- Aufteilung in Microservices (der modulare Monolith bleibt die Architektur).
- Betrieb als SaaS durch adesso (separate Entscheidung, nicht Teil dieser Spec).
- Mehrere Regionen mit aktiver Replikation.

## 4. Konzept

### 4.1 Helm-Chart

- Chart `speclab` mit Deployments für Backend und Frontend (Nginx), Service, Ingress bzw. OpenShift-Route, `HorizontalPodAutoscaler`, `PodDisruptionBudget`, `NetworkPolicy` (Backend nur vom Frontend und vom Ingress-Controller erreichbar, Ausgang nur zu DB, IdP, KI-Anbieter und Integrationen).
- **Datenbank extern** (managed Postgres oder vom Kunden betrieben); optional ein Bitnami-/CloudNativePG-Unterchart für Testumgebungen.
- Liveness/Readiness auf die vorhandenen Actuator-Probes; Startup-Probe für Flyway-Migrationen.
- `values.yaml` deckt ab: Profil, OIDC-Konfiguration (Spec 1), KI-Anbieter-Registry (Spec 2), Integrationen, Ressourcen, Image-Registry, zusätzliche CA-Zertifikate (Unternehmens-Proxy, TLS-Inspection).
- Läuft als Nicht-Root, mit nur lesbarem Root-Dateisystem und ohne zusätzliche Linux-Capabilities (OpenShift `restricted-v2`).

### 4.2 Mehrere Instanzen

- **Live-Kanal-Verteilung:** Ereignisse für den neuen Live-Kanal (SSE pro Projekt) laufen über Postgres `LISTEN/NOTIFY`, damit jede Instanz ihre verbundenen Clients bedient. Es kommt keine neue Infrastruktur dazu. Ein Adapter für Redis bleibt optional.
- **Geplante Jobs** (`WorkflowTimeoutJob`, Ticket-Polling, `RetentionJob`, Repo-Polling) laufen mit **ShedLock** über eine Sperrtabelle in Postgres: pro Lauf genau eine Instanz.
- **Ereignisverarbeitung:** Spring Modulith Event Publication Registry ist bereits transaktional und mehrinstanzfähig; nicht abgeschlossene Ereignisse werden beim Start wiederaufgenommen.
- **Flyway:** Migrationen laufen nur einmal (Flyway sperrt selbst); optional als Kubernetes-Job vor dem Rollout.
- Lasttest (k6, vorhanden) wird um ein Szenario mit zwei Instanzen erweitert und läuft in der CI.

### 4.3 Secrets

- Datenbank-Zugang über `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`; ohne diese Werte startet Produktion nicht (gleiches Fail-fast-Muster wie beim KI-Schlüssel).
- Unterstützung für Secret-Stores über Spring Cloud Vault bzw. Kubernetes-Secrets mit External Secrets Operator (Azure Key Vault, AWS Secrets Manager, HashiCorp Vault).
- Integrations-Zugangsdaten (Jira, Azure DevOps, GitLab, Graph) werden pro Projekt nur als **Verweis** auf ein Secret gespeichert, nie im Klartext in der Datenbank. Wo das nicht geht, werden sie mit einem Schlüssel aus der Umgebung verschlüsselt (Envelope-Encryption).

### 4.4 Observability

- **OpenTelemetry** über Micrometer Tracing und den OTLP-Exporter: Traces von Nginx bis zur Datenbank und zu KI-Aufrufen (mit Modell, Tokens, Dauer; ohne Prompt-Inhalt).
- **Fachliche Metriken:** offene Freigaben je Projekt, eskalierte Gates, fehlgeschlagene Integrationsaufrufe, KI-Fehlerquote und -Latenz je Anbieter, Budgetverbrauch, Outbox-Rückstau.
- **Strukturierte Logs** (JSON) mit Trace-ID; keine personenbezogenen Freitexte in Logs (wird per Test geprüft).
- Mitgelieferte **Grafana-Dashboards** und **Prometheus-Alarmregeln** als Vorschlag (z. B. „Integration seit 30 Minuten fehlerhaft“, „Outbox-Rückstau > 100“, „KI-Fehlerquote > 10 %“).

### 4.5 Lieferkette

- CI erzeugt pro Release eine **SBOM** (CycloneDX für Maven und npm), scannt Images (z. B. Trivy) und bricht bei kritischen Schwachstellen ohne Ausnahme ab.
- Images werden **signiert** (Sigstore/cosign); das Helm-Chart dokumentiert die Signaturprüfung per Admission-Policy.
- **Versionierung:** Semantic Versioning, Release-Notes aus dem eigenen Changelog (SpecLab dokumentiert sich selbst mit SpecLab, Spec 5).
- Abhängigkeits-Updates automatisiert (Renovate oder Dependabot) mit CI als Gate.

### 4.6 Air-Gap

- Alle Laufzeit-Abhängigkeiten im Image (Schriften, Icons; keine CDN-Aufrufe aus dem Frontend).
- KI über einen internen OpenAI-kompatiblen Endpunkt (Spec 2), z. B. vLLM mit einem freigegebenen Modell. SpecLab zeigt im `AiStatus` deutlich, dass ein internes Modell läuft und mit welchen Fähigkeiten.
- Integrationen nur zu internen Systemen (Jira Data Center, Confluence Data Center, GitLab self-managed, Azure DevOps Server).
- Installationspaket: Images als OCI-Archiv, Chart, SBOM, Signaturen und Prüfanleitung.

### 4.7 Upgrades, Backup, Wiederherstellung

- **Upgrade-Leitfaden** pro Version: Migrationsschritte, Laufzeit der Migration, Rücksprung-Möglichkeit (Flyway-Migrationen sind vorwärts; Rücksprung über Backup).
- **Backup:** Leitfaden für `pg_dump` bzw. Point-in-Time-Recovery des Managed-Postgres; die vorhandene Anleitung in `08-operations.md` wird um Kubernetes ergänzt.
- **Wiederherstellungstest** als automatisierter CI-Job: Backup einer Testinstanz einspielen, App starten, Kernabläufe per E2E prüfen, Audit-Kette prüfen (Spec 6).
- Empfohlene Zielwerte als Vorschlag für Kunden: RPO ≤ 24 h (Standard) bzw. ≤ 15 min mit PITR, RTO ≤ 4 h.

## 5. Akzeptanzkriterien

```gherkin
Szenario: Installation per Helm
  Angenommen ein Kubernetes-Cluster mit externer Postgres-Datenbank
  Wenn das Chart mit Produktionswerten installiert wird
  Dann sind alle Pods "ready" und die Anmeldung per OIDC funktioniert

Szenario: Zwei Instanzen, ein Live-Board
  Angenommen zwei Backend-Instanzen laufen
  Und Lena ist mit Instanz 1, Paul mit Instanz 2 verbunden
  Wenn Lena eine Karte verschiebt
  Dann sieht Paul die Änderung ohne Neuladen

Szenario: Job läuft genau einmal
  Angenommen drei Backend-Instanzen laufen
  Wenn der WorkflowTimeoutJob fällig ist
  Dann versendet genau eine Instanz die Erinnerungen

Szenario: Fehlende DB-Zugangsdaten
  Angenommen Produktion ohne DB_PASSWORD
  Wenn das Backend startet
  Dann bricht es mit einer verständlichen Meldung ab

Szenario: Kritische Schwachstelle stoppt Release
  Angenommen der Image-Scan findet eine kritische Schwachstelle ohne dokumentierte Ausnahme
  Dann schlägt die Release-Pipeline fehl und es wird kein Image veröffentlicht
```

## 6. Risiken

- **LISTEN/NOTIFY** hat Grenzen bei sehr vielen Ereignissen; für die erwartete Last (Hunderte gleichzeitige Nutzer) reicht es. Messung im Lasttest, Redis-Adapter als Ausweg.
- **OpenShift-Eigenheiten** (zufällige UIDs, Routen) früh mit einem Testcluster prüfen.
- **Air-Gap-Modelle** sind schwächer als die großen Cloud-Modelle; die Workshop-Qualität muss mit der Evaluation aus Spec 2 gemessen und ehrlich kommuniziert werden.

## 7. Offene Fragen

- Welche Plattform hat der Pilotkunde (AKS, OpenShift, eigene VMs)?
- Soll adesso einen gehosteten Betrieb anbieten? Das wäre eine eigene Produktentscheidung mit eigener Spec.
