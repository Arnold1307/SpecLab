# SpecLab – Prototyp

Start (Docker Desktop muss laufen):

```bash
docker compose up -d db
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo   # http://localhost:8080
cd frontend && npm install && npm run dev                               # http://localhost:5173
```

Ohne Profil `demo` verlangt das Backend einen gültigen `ANTHROPIC_API_KEY` und startet sonst nicht. Der Skript-Modus
(vorbereitete KI-Antworten) gibt es nur im Profil `demo`.

## Alles in Containern

```bash
ANTHROPIC_API_KEY=sk-... docker compose up -d --build   # http://localhost:8081, Produktion mit Claude
SPRING_PROFILES_ACTIVE=demo docker compose up -d --build # http://localhost:8081, Demo-Daten und Skript-KI
```

Die Betriebsarten, Umgebungsvariablen, Backups und Health-Probes stehen in [`docs/08-operations.md`](docs/08-operations.md).

## Demo-Modus (Profil `demo`)

```bash
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Im Profil `demo` werden beim Start die Konten `lena`, `tom`, `sara` und `paul` angelegt (Benutzername = Persona),
alle mit dem Passwort `speclab-demo`. Nur `lena` ist Admin. „Demo zurücksetzen“ (`POST /api/demo/reset`) gibt es
nur in diesem Profil und nur für Admins: Es setzt die Datenbank auf die Demo-Daten zurück, legt die Demo-Konten
neu an und beendet alle Sitzungen. Außerhalb des Profils ist `flyway.clean` gesperrt und die Route liefert 404.

## Anmeldung

SpecLab verlangt eine Anmeldung (Sitzung per Cookie); ohne Sitzung antwortet jede `/api/**`-Route außer den Auth-Endpunkten mit `401`.

- **Demo-Konten** gibt es nur im Profil `demo`: Benutzername = Persona-ID (`lena`, `tom`, `sara`, `paul`), Passwort `speclab-demo`
  (ein dokumentierter Demo-Wert, kein Geheimnis). Ohne das Profil existieren diese Konten nicht.
- **Alle anderen Installationen** legen beim Start ein erstes Admin-Konto über Umgebungsvariablen an:
  - `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` – Benutzername (ohne diese Variable wird kein Konto angelegt)
  - `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` – Passwort, mindestens 10 Zeichen
  - `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` – Persona-ID; fehlt die Persona, wird sie mit Rolle `RE` angelegt
- Weitere Konten legt ein Admin über `/api/admin/users` an (siehe `docs/06-api-reference.md`).
