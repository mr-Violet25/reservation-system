#!/usr/bin/env bash
# Unattended daily backup for Linux/macOS: dump, verify, prune.
#
# Reads scripts/backup.env when present (see scripts/backup.env.example), so the
# password is not in the crontab. Install with, for example:
#   30 23 * * * /path/to/resort/scripts/backup-daily.sh >> /path/to/resort/logs/backup.log 2>&1
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"

if [ -f "$HERE/backup.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$HERE/backup.env"
  set +a
fi

if [ -z "${DB_PASSWORD:-}" ]; then
  echo "$(date '+%Y-%m-%d %H:%M:%S') Backup skipped: DB_PASSWORD is not set in scripts/backup.env"
  exit 1
fi
export MYSQL_PWD="$DB_PASSWORD"
export OUT_DIR="${BACKUP_DIR:-$ROOT/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-30}"
export OUT_DIR

echo "$(date '+%Y-%m-%d %H:%M:%S') Starting backup"
"$HERE/backup.sh"

newest="$(ls -1t "$OUT_DIR"/*.sql 2>/dev/null | head -1 || true)"
if [ -z "$newest" ] || [ ! -s "$newest" ]; then
  echo "$(date '+%Y-%m-%d %H:%M:%S') Backup FAILED: no non-empty dump was written"
  exit 1
fi
echo "$(date '+%Y-%m-%d %H:%M:%S') Backup OK: $newest ($(wc -c <"$newest") bytes)"

find "$OUT_DIR" -name '*.sql' -type f -mtime +"$RETENTION_DAYS" -print -delete
echo "$(date '+%Y-%m-%d %H:%M:%S') Removed dumps older than $RETENTION_DAYS days"
