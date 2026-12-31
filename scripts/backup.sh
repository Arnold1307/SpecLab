#!/usr/bin/env bash
set -euo pipefail

# Täglicher PostgreSQL-Dump für SpecLab (im Compose-Verzeichnis ausführen).
# Beispiel-Cron (täglich 03:15 Uhr):
#   15 3 * * * cd /opt/speclab && ./scripts/backup.sh >> /var/log/speclab-backup.log 2>&1

BACKUP_DIR="${BACKUP_DIR:-./backups}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
COMPOSE_FILES="${COMPOSE_FILES:--f docker-compose.yml -f compose.prod.yml}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

OUT_FILE="${BACKUP_DIR}/speclab-${TIMESTAMP}.dump"
# shellcheck disable=SC2086
docker compose $COMPOSE_FILES exec -T db sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' > "$OUT_FILE"
chmod 600 "$OUT_FILE"

find "$BACKUP_DIR" -name 'speclab-*.dump' -type f -mtime +"$RETENTION_DAYS" -delete
echo "[$(date -u +%FT%TZ)] Backup erstellt: $OUT_FILE"
