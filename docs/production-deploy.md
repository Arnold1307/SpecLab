# Produktions-Deployment (VPS mit automatischem HTTPS)

Mit `compose.prod.yml` und `Caddyfile.prod` läuft SpecLab auf einem einzelnen Linux-Server (Ubuntu/Debian) mit automatischem Let's-Encrypt-Zertifikat, HSTS und abgeschotteter Datenbank.

## Voraussetzungen

- Linux-Server mit Docker + Docker Compose Plugin (`docker compose version`)
- Domain mit A/AAAA-Record auf die Server-IP (z. B. `speclab.example.com`)
- Firewall: nur Ports `22`, `80` und `443` geöffnet (`ufw allow 22,80,443/tcp`)

## 1. Umgebung vorbereiten

```bash
git clone https://github.com/Arnold1307/SpecLab.git /opt/speclab
cd /opt/speclab
cp env-prod.example .env
chmod 600 .env
```

Mindestens folgende Werte in `.env` setzen (starke Zufallswerte z. B. mit `openssl rand -base64 32`):

```dotenv
SPECLAB_DOMAIN=speclab.example.com
ACME_EMAIL=ops@example.com
SPECLAB_DB_USER=speclab
SPECLAB_DB_PASSWORD=<starkes-passwort>
SPECLAB_BOOTSTRAP_ADMIN_USERNAME=admin
SPECLAB_BOOTSTRAP_ADMIN_PASSWORD=<starkes-admin-passwort>
```

> Demo-Konten (`SPECLAB_DEMO_SEED`) bleiben in `compose.prod.yml` fest deaktiviert (`false`).

## 2. Starten

```bash
docker compose -f docker-compose.yml -f compose.prod.yml up -d --build
```

Caddy holt beim ersten Aufruf von `https://<SPECLAB_DOMAIN>` automatisch ein TLS-Zertifikat.

## 3. Prüfen

```bash
docker compose -f docker-compose.yml -f compose.prod.yml ps
curl -fsS "https://${SPECLAB_DOMAIN}/api/health" || true
```

## 4. Backups & Restore

Manuelles Backup:

```bash
chmod +x scripts/backup.sh
./scripts/backup.sh
```

Restore in eine laufende Datenbank:

```bash
docker compose -f docker-compose.yml -f compose.prod.yml exec -T db \
  sh -c 'pg_restore --clean --if-exists -U "$POSTGRES_USER" -d "$POSTGRES_DB"' \
  < backups/speclab-<zeitstempel>.dump
```
