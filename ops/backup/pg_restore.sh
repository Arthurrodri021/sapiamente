#!/usr/bin/env bash
# Restaura um dump (.dump, formato custom -Fc) no PostgreSQL da VPS.
# ATENCAO: SOBRESCREVE o banco atual. Uso: ops/backup/pg_restore.sh <arquivo.dump>
set -euo pipefail

DEPLOY_DIR="${DEPLOY_DIR:-/root/answer}"
cd "$DEPLOY_DIR"
set -a; . ./.env; set +a

DB="${POSTGRES_DB:-sapiamente}"
USER="${DATASOURCE_USERNAME:-sapiamente}"
FILE="${1:?uso: pg_restore.sh <arquivo.dump>}"

[ -f "$FILE" ] || { echo "arquivo nao encontrado: $FILE" >&2; exit 1; }

echo "[restore] ATENCAO: vai sobrescrever o banco '${DB}' com ${FILE}"
echo "[restore] Ctrl+C em 5s para abortar..."; sleep 5

# --clean --if-exists: derruba objetos antes de recriar; --no-owner: ignora dono do dump.
docker compose exec -T postgres pg_restore -U "$USER" -d "$DB" --clean --if-exists --no-owner < "$FILE"

echo "[restore] ok"
