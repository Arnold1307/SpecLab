# SpecLab – Prototyp

Start (Docker Desktop muss laufen):

```bash
docker compose up -d db
cd backend && ./mvnw spring-boot:run      # http://localhost:8080
cd frontend && npm install && npm run dev # http://localhost:5173
```

Ohne `ANTHROPIC_API_KEY` läuft SpecLab im Skript-Modus (vorbereitete KI-Antworten).

## Alles in Containern

```bash
docker compose up --build        # http://localhost:8081
ANTHROPIC_API_KEY=sk-... docker compose up --build   # mit echter KI (Claude)
```

## Demo-Modus (Profil `demo`)

```bash
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

Im Profil `demo` werden beim Start die Konten `lena`, `tom`, `sara` und `paul` angelegt (Benutzername = Persona),
alle mit dem Passwort `speclab-demo`. Nur `lena` ist Admin. „Demo zurücksetzen“ (`POST /api/demo/reset`) gibt es
nur in diesem Profil und nur für Admins: Es setzt die Datenbank auf die Demo-Daten zurück, legt die Demo-Konten
neu an und beendet alle Sitzungen. Außerhalb des Profils ist `flyway.clean` gesperrt und die Route liefert 404.
