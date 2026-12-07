# Fluxo de Deploy — da Feature até Produção

> Este é o guia do **dia a dia**: como sair de uma alteração numa feature branch até ela estar no ar em
> produção. Para o **provisionamento inicial** (VPS, túnel, Neon, Workers, secrets), veja
> `DEPLOY_RUNBOOK.md`. Aqui assumimos que tudo isso já está montado.

## Como o deploy funciona (visão geral)

A branch **`main` é a branch de produção**. Tudo que entra na `main` dispara o deploy automático:

```
feature branch ──PR──> main ──push──> CI (testes)
                                        │  (se verde)
                        ┌───────────────┴───────────────┐
                        ▼                                ▼
        deploy.yml (backend)                 Cloudflare Workers (frontend)
   build imagem Docker → GHCR                build Angular (produção)
   → SSH na VPS → compose pull+up            → publica em sapiamente.com
                        │
                        ▼
             backend novo no ar
      (Flyway aplica migrations no boot)
```

- **Backend:** GitHub Actions builda a imagem, publica no GHCR e faz `docker compose pull && up -d` na VPS via SSH.
- **Frontend:** Cloudflare Workers builda e publica sozinho a cada push na `main`.
- **Banco:** o Flyway aplica as migrations novas **automaticamente** quando o backend sobe.

### Coordenadas do projeto

| Item | Valor |
|------|-------|
| Repositório | `primaldevsdevs/projectAnswer` |
| Branch de produção | `main` |
| Imagem backend | `ghcr.io/primaldevsdevs/projectanswer-backend:latest` |
| VPS | `root@<IP-DA-VPS>`, deploy em `/root/answer` |
| Frontend | Cloudflare Workers → `https://sapiamente.com` |
| API | `https://api.sapiamente.com` (Cloudflare Tunnel → backend na VPS) |
| Banco prod | Neon `sapiamente-prod-sp` (sa-east-1/São Paulo) |

---

## Passo a passo: nova feature → produção

### 1. Criar a feature branch (a partir da `main` atualizada)

```bash
git checkout main
git pull origin main
git checkout -b feature/minha-alteracao
```

### 2. Fazer a alteração e testar **localmente** antes de tudo

Suba o ambiente local (skill `run`, ou manualmente) e valide a mudança de verdade — não confie só no "compila".

```bash
# Backend (perfil test = H2 em memória, igual ao CI)
cd backend && SPRING_PROFILES_ACTIVE=test mvn -B test

# Frontend
cd frontend && npm test -- --watch=false
npm run build -- --configuration production   # tem que passar; é o mesmo build do Workers
```

> Regra de ouro: **se o CI vai rodar, rode você primeiro.** Os dois comandos acima são exatamente o CI
> (`.github/workflows/ci.yml`). Se passam local, passam no CI (salvo instabilidade do GitHub).

### 3. Bump de versão (obrigatório em todo commit)

Incremente a versão **minor** em `backend/pom.xml`, `frontend/package.json` e atualize `README.md`
(versão + data). A skill **`bump-version`** faz isso — é só pedir "vou commitar" que ela roda.

Ex.: `0.53.0 → 0.54.0`.

### 4. Commitar

```bash
git add -A
git commit -m "feat(area): descrição curta (vX.Y.0)"
```

> Mensagem termina com a linha de co-autoria padrão do projeto quando aplicável.

### 5. Push da branch + Pull Request

```bash
git push -u origin feature/minha-alteracao
gh pr create --fill        # ou abra o PR pela interface
```

Ao abrir o PR contra a `main`, o **CI roda automaticamente** (testes de backend + build/test de frontend).
**Espere o CI ficar verde no PR** antes de mergear:

```bash
gh pr checks --watch
```

### 6. Mergear na `main`

Com o CI verde:

```bash
gh pr merge --squash --delete-branch     # ou "Merge" pela interface
```

> A partir daqui é **automático**. O merge é um push na `main` → dispara CI de novo → em verde, dispara o
> `deploy.yml` (backend) e o build do Workers (frontend).

### 7. Acompanhar o deploy

**Backend (GitHub Actions):**
```bash
gh run watch                              # acompanha o run em andamento
gh run list --workflow="Deploy (backend)" --limit 3
```
O `deploy.yml` faz: build da imagem → push no GHCR → SSH na VPS → `docker compose pull && up -d`.

**Frontend (Cloudflare Workers):** acompanhe em *Cloudflare → Workers & Pages → (projeto) → Deployments*.
Cada push na `main` vira um deploy; o anterior fica no histórico (rollback em 1 clique).

### 8. Validar em produção (smoke test)

```bash
curl -s https://api.sapiamente.com/actuator/health      # {"status":"UP"}
```
- Abra `https://sapiamente.com`, faça login, exercite a tela que você mudou.
- Se a mudança tem migration, confira nos logs da VPS que o Flyway aplicou (passo abaixo).

---

## Casos especiais

### Alteração que mexe no banco (nova migration)

- Crie a migration em `backend/src/main/resources/db/migration/` seguindo a convenção
  `V{n}__descricao.sql` (a próxima livre; a última aplicada era **V62**, então **V63+**).
- **Nunca edite uma migration já aplicada** — o Flyway usa checksum e vai quebrar o boot. Corrija com uma nova `V{n+1}`.
- O Flyway aplica **no boot do backend** em prod. Não precisa rodar nada à mão. (`ddl-auto: none` — o
  Flyway é a fonte de verdade do schema; ver `DEPLOY_PRODUCAO.md`.)
- Migrations são **forward-only**: um rollback de imagem **não** desfaz a migration (ver Rollback abaixo).

### Alteração que adiciona uma variável de ambiente nova

O `.env` de produção **não está no CI** — ele vive só na VPS. Se você introduzir uma env var nova:

1. Adicione a variável ao **`docker-compose.yml`** (no bloco `environment:` do serviço `backend`) — este arquivo **está** no repositório e é lido pela VPS.
2. Adicione o valor ao **`.env` da VPS** (`/root/answer/.env`) — manualmente, via SSH.
3. Se o frontend precisar do valor em build-time, ele vai em `frontend/src/environments/environment.prod.ts` (assado no build do Workers), **não** no `.env` da VPS.

> Esquecer o passo 1 ou 2 = a var chega vazia no container. É a causa mais comum de "funciona local, quebra em prod".

### Mudança só no frontend

Mesmo fluxo. O `deploy.yml` (backend) até roda, mas builda uma imagem idêntica e o `compose up` não muda nada relevante — inofensivo. O que importa é o **Workers** rebuildar. (Se quiser, dá pra otimizar o CI com paths-filter no futuro.)

### Mudança só no backend

Mesmo fluxo. O Workers rebuilda um frontend idêntico (rápido, cache) e o backend é atualizado pelo `deploy.yml`.

---

## Deploy manual (sem o pipeline) — procedimento testado

> **Este é o método usado no 1º deploy (2026-07-19/20)**, com o GitHub Actions fora do ar. Ele **builda a
> imagem na própria VPS** a partir do código-fonte — **não precisa de Docker no seu PC nem do GHCR**. Use
> este método sempre que o CI/CD automático não estiver ligado (hoje é o caso — ver `DEPLOY_PRODUCAO.md`).
>
> ⚠️ Enquanto o deploy automático não estiver ativo, **não rode `docker compose pull` na VPS**: a imagem
> em produção é a que foi **buildada localmente na VPS**, e o `pull` a substituiria por uma antiga/inexistente
> no GHCR. Publique mudanças com o rebuild abaixo.

### Backend — rebuild na VPS a partir do fonte

Pré-requisito: as mudanças já **commitadas** (o passo 1 empacota o commit atual — `HEAD`).

```bash
# --- 1) No seu PC (Git Bash), empacota o fonte do backend e envia pra VPS ---
cd "/c/Users/arthu/projeto Answer"
# --force-local: o Git Bash confundiria o "C:" com host remoto sem isso.
git archive --force-local --format=tar.gz -o /c/temp/backend-src.tgz HEAD backend
scp /c/temp/backend-src.tgz root@<IP-DA-VPS>:/root/answer/backend-src.tgz

# --- 2) Na VPS: extrai, builda a imagem e sobe ---
ssh root@<IP-DA-VPS>
cd /root/answer
rm -rf build && mkdir build && tar -xzf backend-src.tgz -C build
docker build -t ghcr.io/primaldevsdevs/projectanswer-backend:latest ./build/backend
docker compose up -d                 # usa a imagem local recém-buildada (não faz pull)

# --- 3) Conferir ---
docker compose ps                    # backend deve ficar "healthy" (~20-30s p/ subir + Flyway)
docker compose logs --tail=40 backend
```
Do seu PC, valide pelo domínio: `curl -s https://api.sapiamente.com/actuator/health` → `{"status":"UP"}`.

> **Se tiver mudanças NÃO commitadas** que você quer testar em prod antes de commitar, troque o passo 1 por
> um tar da árvore de trabalho: `tar --force-local -czf /c/temp/backend-src.tgz --exclude='backend/target' backend`.
> Mas o normal é **commitar antes** de subir.

> **Build lento?** A 1ª build baixa todas as deps Maven (`dependency:go-offline`, ~5-8 min). As seguintes
> reaproveitam o cache de camadas do Docker (se o `pom.xml` não mudou) e ficam bem mais rápidas.

### Aplicar mudança de `.env` na VPS (sem rebuildar)

Trocar um segredo/variável (ex.: `DATASOURCE_URL`, chave do Brevo) **não** exige rebuild — só recriar o container:

```bash
ssh root@<IP-DA-VPS>
cd /root/answer
cp .env .env.bak           # backup
nano .env                  # edite a variável
docker compose up -d --force-recreate --no-deps backend   # recria só o backend com o novo env
docker compose logs --tail=30 backend
```
> Se a variável for **nova** (não existia), lembre de adicioná-la também ao bloco `environment:` do
> `docker-compose.yml` (que **está** no repositório) — senão ela não é repassada ao container.

### Frontend — publicação manual

O frontend é **Cloudflare Workers (Git-connected)**: **todo push na `main` já dispara um rebuild automático**
do site — na prática o "deploy manual" do frontend é só `git push`. Se precisar publicar sem depender do
push (ex.: Git fora do ar), dá para usar o Wrangler direto:

```bash
cd frontend
npm run build                                  # gera dist/frontend/browser
npx wrangler deploy                            # publica os assets (usa frontend/wrangler.jsonc)
```
> Requer o Wrangler autenticado (`npx wrangler login`) na conta Cloudflare. O `wrangler.jsonc` já aponta
> os assets para `dist/frontend/browser` com fallback de SPA.

> **Lembrete de origem cruzada:** o front (`sapiamente.com`) e a API (`api.sapiamente.com`) são origens
> diferentes. Todo serviço Angular deve montar a URL a partir de `environment.apiUrl` (nunca `/api`
> relativo, que aponta para o host do Worker e **não** tem backend). Ver o fix v0.58.0 em `DEPLOY_PRODUCAO.md`.

---

## Rollback

### Backend
```bash
# descubra o SHA anterior (tag sha-XXXXXXX no GHCR / no run do deploy)
ssh root@<IP-DA-VPS>
cd /root/answer
# fixe a imagem anterior no .env:
#   BACKEND_IMAGE=ghcr.io/primaldevsdevs/projectanswer-backend:sha-XXXXXXX
nano .env
docker compose pull backend && docker compose up -d
```
> ⚠️ Rollback de imagem **não desfaz migration** (Flyway é forward-only). Se uma migration nova quebrou algo,
> a correção certa é uma **nova migration `V{n+1}`**, não voltar a imagem.

### Frontend
*Cloudflare → Workers & Pages → (projeto) → Deployments →* deploy anterior *→ Rollback to this deployment* (1 clique).

---

## Acompanhamento rápido (cheat sheet)

```bash
# CI/CD
gh run list --limit 5                 # últimos runs
gh run watch                          # acompanha o atual
gh run view <id> --log-failed         # log só das etapas que falharam

# Produção (VPS)
curl -s https://api.sapiamente.com/actuator/health
ssh root@<IP-DA-VPS> "cd /root/answer && docker compose ps"
ssh root@<IP-DA-VPS> "cd /root/answer && docker compose logs --tail=60 backend"

# Banco (migrations aplicadas)
ssh root@<IP-DA-VPS> "cd /root/answer && docker compose logs backend | grep -i flyway | tail -20"
```

---

## Checklist enxuto (cola na parede)

```
[ ] 1. git checkout main && git pull && git checkout -b feature/...
[ ] 2. alterar + testar LOCAL (mvn -B test / npm test / npm run build --configuration production)
[ ] 3. bump de versão (pom.xml + package.json + README) — skill bump-version
[ ] 4. commit
[ ] 5. push da branch + abrir PR → esperar CI verde (gh pr checks --watch)
[ ] 6. merge na main (squash)
[ ] 7. acompanhar deploy (gh run watch + Workers Deployments)
[ ] 8. smoke test: /actuator/health + abrir sapiamente.com e exercitar a mudança
[ ] +  migration nova? V{n+1}, nunca editar aplicada
[ ] +  env var nova? docker-compose.yml (repo) + .env (VPS)
```
