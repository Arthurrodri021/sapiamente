#!/usr/bin/env bash
# Backup do PostgreSQL da VPS -> arquivo local + (opcional) Cloudflare R2.
# Rodar na VPS. Agende no cron (ex.: diário às 04:00):
#   0 4 * * * /root/answer/ops/backup/pg_backup.sh >> /var/log/sapiamente-backup.log 2>&1
set -euo pipefail

DEPLOY_DIR="${DEPLOY_DIR:-/root/answer}"
cd "$DEPLOY_DIR"

# Carrega credenciais do .env (DATASOURCE_*, POSTGRES_DB, R2_*)
set -a; . ./.env; set +a

DB="${POSTGRES_DB:-sapiamente}"
USER="${DATASOURCE_USERNAME:-sapiamente}"
TS="$(date +%Y%m%d-%H%M%S)"
OUT_DIR="${DEPLOY_DIR}/backups"
FILE="sapiamente-${TS}.dump"
mkdir -p "$OUT_DIR"

echo "[backup] $(date -Is) pg_dump ${DB} -> ${OUT_DIR}/${FILE}"
# -Fc = formato custom (comprimido, restaurável com pg_restore). Roda dentro do container.
docker compose exec -T postgres pg_dump -U "$USER" -d "$DB" -Fc > "${OUT_DIR}/${FILE}"

# Retenção local: mantém os 7 dumps mais recentes.
ls -1t "${OUT_DIR}"/sapiamente-*.dump 2>/dev/null | tail -n +8 | xargs -r rm -f

# Upload para o R2 (S3-compatível) — só se as credenciais R2 estiverem preenchidas.
if [ -n "${R2_ACCOUNT_ID:-}" ] && [ -n "${R2_ACCESS_KEY_ID:-}" ] && [ -n "${R2_SECRET_ACCESS_KEY:-}" ]; then
  BUCKET="${R2_BACKUP_BUCKET:-sapiamente-backups}"
  echo "[backup] upload -> s3://${BUCKET}/db/${FILE}"
  # Upload é best-effort: se falhar (bucket/permissão), NÃO derruba o backup — o dump local já está salvo.
  if docker run --rm \
       -e AWS_ACCESS_KEY_ID="$R2_ACCESS_KEY_ID" \
       -e AWS_SECRET_ACCESS_KEY="$R2_SECRET_ACCESS_KEY" \
       -v "${OUT_DIR}:/data:ro" \
       amazon/aws-cli:latest \
       s3 cp "/data/${FILE}" "s3://${BUCKET}/db/${FILE}" \
       --endpoint-url "https://${R2_ACCOUNT_ID}.r2.cloudflarestorage.com"; then
    echo "[backup] upload R2 ok"
  else
    echo "[backup] AVISO: upload R2 falhou (verifique o bucket '${BUCKET}' e a permissão do token). Backup LOCAL mantido em ${OUT_DIR}."
  fi
else
  echo "[backup] R2 nao configurado — dump mantido apenas local em ${OUT_DIR}"
fi

echo "[backup] $(date -Is) ok"
