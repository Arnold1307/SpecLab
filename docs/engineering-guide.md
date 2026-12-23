# SpecLab: Engineering- und Dokumentationsleitfaden

## Produkt und Architektur

SpecLab unterstützt spezifikationsgetriebene Softwareentwicklung: Spezifikation und Architektur werden als überprüfbare Eingaben für Umsetzung und Review genutzt. Die Anwendung besteht aus Spring-Backend, React-Frontend und gemeinsam genutzten Verträgen. Der aktuelle Funktionsumfang und die Start-/Testbefehle stehen in [README](../README.md) und [Introduction](../INTRODUCTION.md).

## Dokumentationsquellen und Einstieg

- [CLAUDE.md](../CLAUDE.md) erklärt vorhandene Projekt-Agents, Skills, Build-Befehle und Modulgrenzen.
- [`docs/README.md`](README.md) und [Architektur](02-architecture.md) verweisen auf die Details; weitere API-, Datenmodell-, Qualitäts- und Betriebsdokumente liegen in [`docs/`](./).
- [SDD-Grundlage](01.1_SDD_Spec_Driven_v10.md) erläutert den Spezifikationsprozess; die ausführlichen Architektur-, API-, Datenmodell- und Betriebsdokumente liegen in diesem `docs/`-Verzeichnis.
- [Lokale Demo](local-demo.md) beschreibt den aktivierbaren Demo-Nutzer und die Abgrenzung zwischen Seed- und Screenshot-Daten.
- Bestehende Projektrollen und Skills liegen in [`.claude/agents/`](../.claude/agents/) und [`.claude/skills/`](../.claude/skills/).

## Änderungsablauf

1. Bei fachlicher Änderung zuerst die betroffene Spezifikation aktualisieren und ihre Annahmen prüfen.
2. Bei Backend-Arbeit Modulgrenzen und Verträge beachten; bei Frontend-Arbeit Datenfluss und API-Kontrakte aus CLAUDE.md verwenden.
3. Spezifikation, Implementierung, Tests, API-/Datenmodelldoku und Roadmap gemeinsam abgleichen.
4. Niemals einen geplanten oder im Demo-Profil verfügbaren Ablauf als allgemein aktivierte Produktfunktion darstellen.
5. Verwende vorhandene `spec-driven-change`, `change-verification`, `react-feature` oder Spring-Modul-Skills statt Duplikate zu erstellen.

## Qualität

Die genauen Maven-, Frontend- und Testbefehle stehen in [CLAUDE.md](../CLAUDE.md) und [README](../README.md). Führe für Änderungen mindestens die passende gezielte Prüfung aus; melde übersprungene Tests oder fehlende lokale Abhängigkeiten ausdrücklich. Prüfe lokale Links und `git diff --check`.

## Git-Historie und Pull Requests

Für freigegebene Historienbereinigungen gilt die lokale
[Checkliste](../.agents/skills/git-historienbereinigung/SKILL.md): Zugangsdaten zuerst
sperren oder rotieren, Referenzen und Sicherungen prüfen und GitHub-PR-Refs gesondert behandeln.
