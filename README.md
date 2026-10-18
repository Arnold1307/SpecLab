# SpecLab – Prototyp

Start (Docker Desktop muss laufen):

```bash
docker compose up -d db
cd backend && ANTHROPIC_API_KEY=sk-... ./mvnw spring-boot:run          # http://localhost:8080
cd frontend && npm install && npm run dev                               # http://localhost:5173
```

Das Backend verlangt einen gültigen `ANTHROPIC_API_KEY` und startet sonst nicht.

## Alles in Containern

```bash
ANTHROPIC_API_KEY=sk-... docker compose up -d --build   # http://localhost:8081, mit Claude
```

Die Betriebsarten, Umgebungsvariablen, Backups und Health-Probes stehen in [`docs/08-operations.md`](docs/08-operations.md).

## Anmeldung

SpecLab verlangt eine Anmeldung (Sitzung per Cookie); ohne Sitzung antwortet jede `/api/**`-Route außer den Auth-Endpunkten mit `401`.

- Ein erstes Admin-Konto legt SpecLab beim Start über Umgebungsvariablen an:
  - `SPECLAB_BOOTSTRAP_ADMIN_USERNAME` – Benutzername (ohne diese Variable wird kein Konto angelegt)
  - `SPECLAB_BOOTSTRAP_ADMIN_PASSWORD` – Passwort, mindestens 10 Zeichen
  - `SPECLAB_BOOTSTRAP_ADMIN_PERSONA` – Persona-ID; fehlt die Persona, wird sie mit Rolle `RE` angelegt
- Weitere Konten legt ein Admin über `/api/admin/users` an (siehe `docs/06-api-reference.md`).
