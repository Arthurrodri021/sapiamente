# Migração do Banco: Neon → PostgreSQL na VPS

> Objetivo: sair do Neon (que estourava cota) e passar a hospedar o banco **na própria VPS
> Hostinger KVM2**, num container `postgres` ao lado do backend. Fonte de verdade dos dados:
> a **base atual do Neon** (`sapiamente-uat-sp`, PG 18) — a base antiga travada foi abandonada.

## O que muda

- Sobe um serviço `postgres:18-alpine` no `docker-compose.yml` (rede interna `data`, volume `pgdata`,
  sem portas expostas ao host).
- `DATASOURCE_URL` deixa de apontar para o Neon e passa a apontar para o serviço interno
  `postgres:5432` (sem SSL — tráfego interno da VPS).
- O backend ganha `mem_limit: 2g` para o heap (MaxRAMPercentage 75%) não competir com o Postgres.
- O schema continua sendo criado/validado pelo **Flyway** — nada muda nas migrations.

> ⚠️ O `deploy.yml` **não** copia o `docker-compose.yml`/`.env` para a VPS — ele só faz
> `docker compose pull && up` em `/root/answer`. Portanto **estas mudanças de infra são aplicadas
> manualmente na VPS** (git pull ou edição direta dos arquivos em `/root/answer`).

---

## Pré-requisitos

- Acesso SSH à VPS (`/root/answer` = diretório do compose).
- Docker + Docker Compose já instalados (já é o caso).
- A connection string da base de origem (Neon `fancy-art` / `sapiamente-uat-sp`). Use a
  **connection string DIRETA** (host **sem** `-pooler`), pois o pgBouncer do pooler não combina com dump.
  - Onde pegar: console do Neon → projeto `sapiamente-uat-sp` → Connection Details → "Direct connection".
  - Formato: `postgresql://<user>:<senha>@ep-xxx.REGION.aws.neon.tech/neondb?sslmode=require`

---

## Passo 1 — Atualizar arquivos na VPS

Na VPS, em `/root/answer`:

1. Atualize o `docker-compose.yml` (com o serviço `postgres`) — via `git pull` do repo ou substituindo o arquivo.
2. Edite o `.env` e ajuste a seção do banco:

   ```env
   DATASOURCE_URL=jdbc:postgresql://postgres:5432/sapiamente?sslmode=disable
   DATASOURCE_USERNAME=sapiamente
   DATASOURCE_PASSWORD=<escolha-uma-senha-forte>
   POSTGRES_DB=sapiamente
   # opcional, para backup no R2:
   R2_BACKUP_BUCKET=sapiamente-backups
   ```

   > A senha aqui é a senha do **novo** Postgres da VPS (você define). O container `postgres` é
   > criado com esse usuário/senha na primeira subida; depois disso, mudar a senha no `.env`
   > **não** altera a senha já gravada no volume `pgdata`.

---

## Passo 2 — Subir SÓ o Postgres

```bash
cd /root/answer
docker compose up -d postgres
docker compose ps          # postgres deve ficar "healthy"
docker compose logs -f postgres   # (opcional) acompanhar o boot
```

Isso cria o banco `sapiamente` vazio. **Ainda não suba o backend** — o Flyway criaria o schema do
zero e a gente quer restaurar o dump com os dados primeiro.

---

## Passo 3 — Migrar os dados da base atual (Neon → VPS)

Fazemos o `pg_dump` da origem e o `pg_restore` no Postgres da VPS **usando o próprio container**
(o cliente PG 18 dele evita problema de versão). Rode na VPS:

```bash
cd /root/answer
mkdir -p backups

# 3.1 — Dump da base de origem (Neon). Troque pela connection string DIRETA (sem -pooler).
NEON="postgresql://neondb_owner:<SENHA>@ep-xxx.REGION.aws.neon.tech/neondb?sslmode=require"
docker compose exec -T postgres sh -c "pg_dump \"$NEON\" -Fc --no-owner" > backups/from-neon.dump

# 3.2 — Restaura no Postgres da VPS (banco 'sapiamente')
docker compose exec -T postgres pg_restore -U sapiamente -d sapiamente --clean --if-exists --no-owner < backups/from-neon.dump
```

> O dump inclui o schema, os dados **e** a tabela `flyway_schema_history`. Ao subir o backend depois,
> o Flyway vê o histórico já preenchido e **não recria nada** (aplica só migrations novas, se houver).

---

## Passo 4 — Validar antes de virar a chave

```bash
docker compose exec -T postgres psql -U sapiamente -d sapiamente -c \
  "SELECT (SELECT count(*) FROM users) AS users, (SELECT count(*) FROM exams) AS exams, (SELECT count(*) FROM questions) AS questions;"
```

Esperado (fonte atual, 02/09/2026): **users=3, exams=7, questions=645**. Confira que bate.

---

## Passo 5 — Subir o backend (e o resto)

```bash
docker compose up -d          # sobe backend + cloudflared (postgres já está no ar)
docker compose logs -f backend | grep -i flyway   # deve dizer "Successfully validated" / "up to date"
curl -fsS http://localhost:8080/actuator/health   # {"status":"UP"} (ou via a URL pública)
```

Faça um smoke test pela URL pública: login, listar simulados, abrir uma questão com imagem.

---

## Backup automático (recomendado ligar já)

Os scripts estão em `ops/backup/`. Na VPS:

```bash
chmod +x /root/answer/ops/backup/*.sh
# testa um backup manual:
/root/answer/ops/backup/pg_backup.sh
# agenda diário às 04:00:
( crontab -l 2>/dev/null; echo "0 4 * * * /root/answer/ops/backup/pg_backup.sh >> /var/log/sapiamente-backup.log 2>&1" ) | crontab -
```

- Guarda os 7 dumps mais recentes em `/root/answer/backups/`.
- Se `R2_ACCOUNT_ID/R2_ACCESS_KEY_ID/R2_SECRET_ACCESS_KEY` estiverem no `.env`, também envia para o
  bucket `${R2_BACKUP_BUCKET}` (crie um bucket **separado** só para backups no R2).

**Restaurar** um backup: `ops/backup/pg_restore.sh backups/sapiamente-YYYYMMDD-HHMMSS.dump`.

---

## Rollback (se algo der errado)

O Neon **continua no ar** (a base `sapiamente-uat-sp` não foi apagada). Para voltar:

1. No `.env` da VPS, reponha o `DATASOURCE_URL/USERNAME/PASSWORD` **do Neon** (connection string direta).
2. `docker compose up -d backend` (não precisa mexer no container postgres).

Só remova/derrube a base do Neon depois de alguns dias com a VPS estável.

---

## Notas de capacidade (KVM2, 8 GB)

- Postgres: `shared_buffers=1536MB`, `mem_limit=2560m`; backend `mem_limit=2g`. Sobra ~2,5–3 GB para
  page cache do SO + folga. Confortável para o soft-launch.
- Se a base crescer muito, os knobs do Postgres estão no `command:` do serviço no `docker-compose.yml`
  (ajustáveis) e a VPS pode subir para KVM4 sem mudar nada da aplicação.
