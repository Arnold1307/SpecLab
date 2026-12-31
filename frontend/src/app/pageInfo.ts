export type PageInfo = {
  title: string;
  /** Was macht die Seite? */
  purpose: string;
  /** Wie geht sie? Die typischen Schritte, in Reihenfolge. */
  steps: string[];
  /** Wichtige Hinweise, z. B. Rollen oder Grenzen. */
  notes?: string[];
};

type Entry = { pattern: RegExp; info: PageInfo };

const COMING_SOON: PageInfo = {
  title: 'Noch in Arbeit',
  purpose: 'Diese Seite ist geplant, aber noch nicht umgesetzt.',
  steps: [],
};

// Reihenfolge ist wichtig: der erste passende Eintrag gewinnt.
const ENTRIES: Entry[] = [
  {
    pattern: /^\/$/,
    info: {
      title: 'Mein Tag',
      purpose: 'Deine persönliche Startseite. Sie zeigt, was als Nächstes von dir erwartet wird.',
      steps: [
        'Die Liste „Deine nächsten Schritte“ durchgehen.',
        'Einen Eintrag anklicken, um direkt zum passenden Feature und Schritt zu springen.',
      ],
      notes: ['Die Aufgaben richten sich nach deiner Rolle (RE, DEV, QA, PO, Reviewer).'],
    },
  },
  {
    pattern: /^\/login$/,
    info: {
      title: 'Anmelden',
      purpose: 'Melde dich bei SpecLab an, um Features, Specs und Projektwissen zu bearbeiten.',
      steps: [
        'Melde dich mit deinem Organisationskonto oder mit dem lokalen Konto an.',
        'Öffne nach der Anmeldung das Feature, an dem du arbeiten möchtest.',
      ],
      notes: ['Lokale Konten sind für Notfall-Administratoren oder lokale Entwicklungsumgebungen gedacht.'],
    },
  },
  {
    pattern: /^\/(neu\/feature|items\/new)$/,
    info: {
      title: 'Neues Feature',
      purpose: 'Legt ein neues Feature an. Jedes Feature hängt an einem JIRA-Ticket.',
      steps: [
        'Links ein offenes JIRA-Ticket wählen, oder über „Neues Ticket anlegen“ ein neues Ticket erstellen.',
        '„Feature anlegen & Werkstatt starten“ klicken.',
        'SpecLab öffnet danach die Werkstatt des Features.',
      ],
    },
  },
  {
    pattern: /^\/neu\/incident$/,
    info: {
      ...COMING_SOON,
      title: 'Neues Incident',
      purpose: 'Dieser Bereich ist für die Erfassung eines Incidents vorgesehen.',
      steps: ['Die Erfassung ist noch nicht verfügbar. Kehre zum Board zurück, um bestehende Features zu bearbeiten.'],
    },
  },
  {
    pattern: /^\/board$/,
    info: {
      title: 'Board',
      purpose: 'Kanban-Board mit allen Features. Jede Karte steht in der Spalte ihrer aktuellen Phase.',
      steps: [
        'Eine Karte anklicken, um das Feature zu öffnen.',
        'Zum Verschieben: Karte mit der Leertaste aufnehmen, mit den Pfeiltasten bewegen, mit der Leertaste ablegen.',
        'Ein Schritt zurück verlangt eine Begründung.',
      ],
      notes: ['Als PO ist das Board nur lesend.'],
    },
  },
  {
    pattern: /^\/workflows\/board$/,
    info: {
      title: 'Workflow Board',
      purpose: 'Zeigt alle Features nach Workflow-Stufe, also wo sie gerade im Freigabeprozess stehen.',
      steps: [
        'Jede Spalte entspricht einer Stufe des Workflows.',
        'Unten sieht man die verfügbaren Workflow-Vorlagen (z. B. Standard Approval, Fast-Track).',
        'Eine Karte anklicken, um das Feature zu öffnen.',
      ],
      notes: ['Stufen mit Fristen können automatisch eskalieren.'],
    },
  },
  {
    pattern: /^\/freigaben$/,
    info: {
      title: 'Freigaben',
      purpose: 'Zeigt die Features, die auf eine Freigabe (Gate 1) warten. Hier entscheidet die zuständige Rolle.',
      steps: [
        'Die Anzahl am Menüpunkt zeigt, wie viele Freigaben offen sind.',
        'Ein Feature öffnen und die Spec prüfen.',
        'Im Schritt „Freigabe“ freigeben oder Änderungen anfordern.',
      ],
      notes: ['Wer freigibt, ist im Workflow festgelegt. Die Entscheidung wird protokolliert.'],
    },
  },
  {
    pattern: /^\/abnahmen$/,
    info: {
      title: 'Abnahmen',
      purpose: 'Zeigt Features, die auf Staging bereitstehen und auf die Abnahme durch QA und RE warten (Gate 2).',
      steps: [
        'Ein Feature auswählen und die Abnahme-Kriterien der Spec prüfen.',
        'Entscheiden: abnehmen oder einen Retest anfordern.',
        'Jede Entscheidung wird pro Spec-Version protokolliert.',
      ],
    },
  },
  {
    pattern: /^\/wissen$/,
    info: {
      title: 'Wissensbasis',
      purpose: 'Hier findest du gesammelte Projektentscheidungen und wiederverwendbares Wissen für die Arbeit an Features.',
      steps: [
        'Wähle ein Projekt und suche nach einem Thema oder Begriff.',
        'Prüfe die Quelle und den Kontext, bevor du Wissen in eine Spec übernimmst.',
      ],
    },
  },
  {
    pattern: /^\/suche$/,
    info: {
      title: 'Suche',
      purpose: 'Suche nach Features und Projektwissen, ohne die aktuelle Ansicht manuell durchsuchen zu müssen.',
      steps: [
        'Gib einen Begriff oder ein Ticket ein.',
        'Öffne einen Treffer und prüfe den angezeigten Projekt- und Versionskontext.',
      ],
    },
  },
  {
    pattern: /^\/admin\/settings$/,
    info: {
      title: 'Administration & Verbindungen',
      purpose: 'Hier verwaltest du administrative Einstellungen und Verbindungen zu externen Diensten.',
      steps: [
        'Prüfe zuerst den aktuellen Verbindungsstatus.',
        'Ändere Einstellungen nur, wenn du für die jeweilige Integration zuständig bist.',
      ],
      notes: ['Zugangsdaten werden serverseitig geschützt; teile sie nicht in Specs oder Kommentaren.'],
    },
  },
  {
    pattern: /^\/projects$/,
    info: {
      title: 'Projekte',
      purpose: 'Verwaltung der Projekte. Jedes Projekt hat einen eigenen Schlüssel, Mitglieder und eine Standard-Workflow-Vorlage.',
      steps: [
        'Über „Neues Projekt anlegen“ ein Projekt mit Schlüssel und Beschreibung erstellen.',
        'Ein Projekt auswählen, um Mitglieder zu verwalten und SSO-Gruppen zuzuordnen.',
        'Die Standard-Workflow-Vorlage bestimmt, welche Freigabeschritte neue Features durchlaufen.',
      ],
      notes: ['Das Projekt oben links bestimmt, welche Features du siehst.'],
    },
  },
  {
    pattern: /^\/tokens$/,
    info: {
      title: 'API-Tokens',
      purpose: 'Erstellt persönliche Zugriffstoken für die API, z. B. für Skripte oder den Coding-Agenten.',
      steps: [
        'Über „Neuen API-Token erstellen“ einen Namen und die Berechtigungen (Scopes) wählen.',
        'Den Token nach dem Erstellen sofort kopieren.',
      ],
      notes: ['Der Klartext wird nur einmal angezeigt. Danach ist er nicht mehr abrufbar.'],
    },
  },
  {
    pattern: /^\/(code|ask-code|ask)$/,
    info: {
      title: 'Fragen /ask',
      purpose: 'Stellt Fragen zur Wissensbasis des ausgewählten Projekts. Antworten nennen Quellen und fehlenden Kontext.',
      steps: [
        'Ein Projekt und optional eine Spec-Version als Kontext auswählen.',
        'Eine Frage eingeben, z. B. „Wo wird die Freigabe geprüft?“.',
        'Die Antwort mit ihren Quellverweisen lesen und prüfen.',
      ],
      notes: ['Historischer Code-Kontext wird nur bei belegtem Versionsstand verwendet. Antworten und Quellen fachlich prüfen.'],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/retro\/?$/,
    info: {
      title: 'Rückblick',
      purpose: 'Der Rückblick fasst Erfahrungen aus dem Feature zusammen und hilft, wiederverwendbares Projektwissen festzuhalten.',
      steps: [
        'Prüfe den vorgeschlagenen Rückblick und die zugrunde liegenden Ereignisse.',
        'Übernimm nur passende Erkenntnisse in die Wissensbasis.',
      ],
      notes: ['Vorschläge sind Hilfestellungen; prüfe sie vor einer Übernahme.'],
    },
  },
  {
    pattern: /^\/(versionen|versions)$/,
    info: {
      title: 'Versionen, Releases & Archiv',
      purpose: 'Zeigt, welche Spec-Version released ist und wie eine Demo-Simulation verlaufen ist. Hier lassen sich Versionen archivieren.',
      steps: [
        'Ein Feature auswählen.',
        'Die Demo-Simulation-Phasen und den Changelog der Version ansehen.',
        'Eine abgeschlossene Version über „Version archivieren“ ablegen.',
      ],
    },
  },
  {
    pattern: /^\/archiv$/,
    info: {
      title: 'Archiv',
      purpose: 'Listet alle Features, deren Spec-Version archiviert ist, mit dem Änderungsverlauf (Changelog).',
      steps: [
        'Nach Schlüssel oder Titel suchen.',
        'Den Changelog eines archivierten Features ansehen.',
        'Über „Zum Feature“ zur Spec des Features springen.',
      ],
    },
  },
  {
    pattern: /^\/trends$/,
    info: { ...COMING_SOON, title: 'Trends' },
  },
  {
    pattern: /^\/admin\/users$/,
    info: {
      title: 'Konten',
      purpose: 'Verwaltung der Benutzerkonten. Nur für Admins.',
      steps: [
        'Bestehende Konten mit Rolle und Persona ansehen.',
        'Über „Neues Konto“ ein Konto mit Benutzername und Passwort (mind. 10 Zeichen) anlegen.',
      ],
      notes: ['Ohne Admin-Rolle siehst du stattdessen „Keine Berechtigung“.'],
    },
  },
  {
    pattern: /^\/audit$/,
    info: {
      title: 'Audit-Log',
      purpose: 'Protokoll aller wichtigen Ereignisse: Übergänge, Freigaben und Workflow-Aktionen. Nicht veränderbar.',
      steps: [
        'Mit den Filtern nach Projekt oder Zeitraum eingrenzen.',
        'Über „CSV exportieren“ die Einträge herunterladen.',
      ],
      notes: ['Nur für Admins und Auditoren.'],
    },
  },
  // Feature-Detailseiten: /items/:key und deren Tabs
  {
    pattern: /^\/items\/[^/]+\/?$/,
    info: {
      title: 'Feature-Übersicht',
      purpose: 'Der Einstieg in ein Feature. Zeigt, worum es geht, den bisherigen Verlauf und in welcher Phase es steht.',
      steps: [
        'Oben den Pfad der Phasen ansehen, um die aktuelle Stufe zu erkennen.',
        'Über die Tabs in die einzelnen Phasen wechseln: Werkstatt, Spec, Freigabe, Abnahme, Release.',
      ],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/werkstatt\/?$/,
    info: {
      title: 'Werkstatt',
      purpose: 'Hier entsteht die Spec im Gespräch mit der KI. Die KI stellt Rückfragen, bis Unklarheiten geklärt sind.',
      steps: [
        'Den Dialog mit dem KI-Sparringpartner führen und Fragen beantworten.',
        'Entscheidungen werden automatisch festgehalten.',
        '„Auf Herz & Nieren prüfen“ lässt die KI die Anforderungen gezielt hinterfragen.',
        'Wenn die KI „weiter zum nächsten Schritt“ empfiehlt, zur Spec wechseln.',
      ],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/spec\/?$/,
    info: {
      title: 'Spec',
      purpose: 'Die Spezifikation des Features: Anforderungen, Szenarien, Quellen und Annahmen für die lokale Übergabe.',
      steps: [
        'Den Inhalt der Spec prüfen und bearbeiten.',
        'Szenarien hinzufügen oder anpassen.',
        'Die freigegebene Version als Markdown-Paket für das lokale Entwicklungswerkzeug exportieren.',
      ],
      notes: ['Jede Änderung erzeugt eine neue Spec-Version. Freigegebene Versionen bleiben unverändert.'],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/freigabe\/?$/,
    info: {
      title: 'Freigabe (Gate 1)',
      purpose: 'Die Spec wird zur Freigabe eingereicht und von den zuständigen Rollen geprüft.',
      steps: [
        'Die Spec zur Freigabe einreichen, sobald sie fertig ist.',
        'Die Entscheidungen der Prüfer abwarten.',
        'Bei Änderungswünschen die Spec überarbeiten und erneut einreichen.',
      ],
      notes: ['Die Freigabe folgt dem Workflow des Projekts. Manche Schritte verlangen zwei Rollen (Vier-Augen-Prinzip).'],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/abnahme\/?$/,
    info: {
      title: 'Abnahme (Gate 2)',
      purpose: 'Die Umsetzung auf Staging wird gegen die Spec abgenommen, durch QA und RE.',
      steps: [
        'Die Abnahme-Kriterien der freigegebenen Spec-Version prüfen.',
        'Abnehmen oder einen Retest anfordern.',
      ],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/release\/?$/,
    info: {
      title: 'Release & Demo-Simulation',
      purpose: 'Das Feature wird released. Eine Demo-Simulation zeigt die Phasen bis zur Auslieferung.',
      steps: [
        'Die Demo-Simulation starten.',
        'Die Demo-Simulationsphasen verfolgen, bis das Feature ausgeliefert ist.',
      ],
    },
  },
  {
    pattern: /^\/items\/[^/]+\/compliance\/?$/,
    info: {
      title: 'Compliance & Trace',
      purpose: 'Nachweis für Audits: zeigt, welche Entscheidungen und Freigaben es gibt und wo Nachweise fehlen.',
      steps: [
        'Unter „Nachweislücken“ prüfen, ob etwas fehlt.',
        'Über „Trace herunterladen“ den Nachweis exportieren.',
      ],
      notes: ['Nur für Admins und Auditoren.'],
    },
  },
];

const FALLBACK: PageInfo = {
  title: 'Seite nicht gefunden',
  purpose: 'Diese Adresse gehört zu keiner verfügbaren SpecLab-Seite.',
  steps: ['Nutze die Navigation, um zum Board oder zu einem anderen verfügbaren Bereich zurückzukehren.'],
};

/** Liefert die Beschreibung zu einem Pfad. Unbekannte Pfade bekommen einen neutralen Text. */
export function getPageInfo(pathname: string): PageInfo {
  return ENTRIES.find((e) => e.pattern.test(pathname))?.info ?? FALLBACK;
}
