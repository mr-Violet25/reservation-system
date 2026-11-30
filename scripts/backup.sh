#!/usr/bin/env bash
# Dumps sergis_resort to backups/sergis_resort-YYYYmmdd-HHMMSS.sql.
#
# Connection settings come from the environment so nothing secret lives in the repo:
#   DB_HOST (127.0.0.1)  DB_PORT (3306)  DB_NAME (sergis_resort)  DB_USER (sergis_app)
#   MYSQLDUMP  full path to mysqldump when it is not on PATH (XAMPP: /c/xampp/mysql/bin/mysqldump.exe)
#   MYSQL_PWD  password for unattended runs; without it mysqldump prompts.
set -euo pipefail

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-sergis_resort}"
DB_USER="${DB_USER:-sergis_app}"
MYSQLDUMP="${MYSQLDUMP:-mysqldump}"
OUT_DIR="${OUT_DIR:-backups}"

mkdir -p "$OUT_DIR"
stamp="$(date +%Y%m%d-%H%M%S)"
target="$OUT_DIR/${DB_NAME}-${stamp}.sql"

# -p always prompts, so only pass it when there is no MYSQL_PWD to use.
auth=(--user="$DB_USER")
if [ -z "${MYSQL_PWD:-}" ]; then
  auth+=(-p)
fi

"$MYSQLDUMP" \
  --host="$DB_HOST" --port="$DB_PORT" --protocol=TCP \
  --single-transaction --routines --triggers --default-character-set=utf8mb4 \
  --result-file="$target" "${auth[@]}" "$DB_NAME"

echo "Backup written to $target"
