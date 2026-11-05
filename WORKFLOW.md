# Workflow – SpecLab

Der Weg einer Anforderung durch die Spec-Phase bis zur Übergabe. Drei Gates steuern den Ablauf; ein Export gibt die freigegebene Spec an die Umsetzung weiter.

## Ablauf

```
Feature / Work Item
      │
      ▼
Entwurf (KI-Rückfragen, Qualitätsampel)
      │  Einreichen (Begründung bei offenen Befunden)
      ▼
Review ──► Gate 1: Freigabe ──► Ticket-Plan ──► Export factory-spec/v1 ──► ACTOR / Pontix / Prüfstand
                                                      │
                                                      ▼
                                       Umsetzung und Merge Request
      │
      ▼
Gate 2: Abnahme ──► Gate 3: Release ──► Archiv ──► Spec-Retro (Wissenseinträge)
```

## Gates

| Gate | Wer | Was wird geprüft | Ergebnis |
|---|---|---|---|
| 1 Freigabe | Reviewer, PO | Qualität, offene Befunde mit Begründung | Spec-Version freigegeben |
| 2 Abnahme | PO | Umsetzung entspricht der Spec | Abgenommen |
| 3 Release | Release-Verantwortlicher | Bereitstellung | Veröffentlicht, archiviert |

Die Workflow-Vorlage bestimmt, welche Gates nötig sind:

| Vorlage | Für |
|---|---|
| `standard-approval` | Normale Änderungen mit allen drei Gates |
| `fast-track` | Kleine Änderungen mit verkürzter Freigabe |
| `security-review` | Änderungen mit Security-Bezug, zusätzliche Prüfung |
| `urgent-hotfix` | Notfälle; Gates werden nachgeholt |

Eskalation nach Timeout und Benachrichtigungen laufen über das Workflow-Modul.

## Übergabe an die Umsetzung

1. Freigegebene Spec exportieren (`factory-spec/v1`, Markdown mit Prüfsumme).
2. Ticket-Plan wird an Jira übergeben.
3. ACTOR oder Flightdeck importiert das Paket; die Import-Quittung kommt zurück (ACTOR: seit 4. November).
4. Der Prüfstand prüft den Merge Request gegen die Akzeptanzkriterien.

## Abweichungen

- **Pontix-Validator nicht erreichbar:** Mit aktivierter Prüfung schlägt der Export fehl (fail closed). Ohne Aktivierung gilt die lokale Strukturprüfung.
- **Jira nicht erreichbar:** Die lokalen Fallback-Adapter übernehmen; die Synchronisation läuft beim nächsten Versuch.

## Offen

- Ticket-Plan im Importmodell.
- Ende-zu-Ende-Import mit realen Zielsystemen.
