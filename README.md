# SpecLab – Prototyp

Start (Docker Desktop muss laufen):

```bash
docker compose up -d db
cd backend && ./mvnw spring-boot:run      # http://localhost:8080
cd frontend && npm install && npm run dev # http://localhost:5173
```

Ohne `ANTHROPIC_API_KEY` läuft SpecLab im Skript-Modus (vorbereitete KI-Antworten).
