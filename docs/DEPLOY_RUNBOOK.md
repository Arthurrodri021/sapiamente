# Runbook de Deploy — Fase 9

> Contexto das decisões (2026-07-13):
> - **Domínio:** marca ainda indefinida → **lançamento público segurado**. Este runbook cobre um
>   **staging sem domínio** (validar o pipeline ponta a ponta) e marca o que muda quando o domínio existir.
> - **VPS:** ainda **não contratada** → ver §1 (especificação recomendada).
> - **Pagamento:** **soft-launch grátis** → Asaas produção fica **desligado** (MockPaymentProvider). Ninguém é cobrado.

## Arquitetura alvo

```
Navegador
   │
   ├── Frontend  → Cloudflare Pages  (build Angular, *.pages.dev no staging)
   │
   └── API       → Cloudflare (borda) → Cloudflare Tunnel → container backend (VPS Hostinger)
                                                                │
                        Neon (Postgres) ── R2 (imagens/CDN) ── Brevo (e-mail)
```

A origem (backend) **nunca** expõe porta ao host — só o `cloudflared` alcança o container pela rede interna do compose.

---

## 1. Especificação da VPS (antes de contratar)

O backend é um Spring Boot (JVM 21) num container; o Neon é externo (não roda banco na VPS). Carga de MVP.

| Item | Mínimo | Recomendado | Observação |
|------|--------|-------------|------------|
| vCPU | 2 | 2 | JVM + cloudflared folgados |
| RAM  | 2 GB | **4 GB** | JVM sob carga + build cache; 2 GB aperta |
| Disco | 40 GB SSD | 50 GB NVMe | imagem + logs + camadas Docker |
| OS | Ubuntu 22.04 LTS | Ubuntu 24.04 LTS | suporte longo |
| Rede | — | — | sem IP fixo necessário (o túnel é saída) |

> Na Hostinger, o plano **KVM 2** (2 vCPU / 8 GB) sobra; o **KVM 1** (1 vCPU / 4 GB) roda, mas fica no limite sob build/carga. Comece no KVM 2 se o orçamento permitir.

**Nada de portas abertas:** com o Cloudflare Tunnel, a VPS não precisa de porta 80/443 exposta. Deixe o firewall só com **SSH (22)** liberado — de preferência restrito ao seu IP.

---

## 2. Pré-requisitos (uma vez)

- [ ] Conta GitHub com o repositório (imagem publicada no GHCR)
- [ ] Conta Cloudflare (Pages + Tunnel + R2)
- [ ] Projeto Neon provisionado (banco de produção separado do dev)
- [ ] Conta Brevo (e-mail transacional)
- [ ] VPS contratada (§1) com acesso SSH por chave

---

## 3. Provisionar a VPS

```bash
# 3.1 — acesso e atualização
ssh usuario@IP_DA_VPS
sudo apt update && sudo apt upgrade -y

# 3.2 — Docker + compose plugin (script oficial)
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker $USER   # relogar para valer

# 3.3 — firewall: só SSH
sudo ufw allow OpenSSH
sudo ufw enable

# 3.4 — diretório de deploy
mkdir -p ~/answer && cd ~/answer
```

Copie para `~/answer` (via `scp` ou `git`):
- `docker-compose.yml`
- `.env` (a partir do `.env.prod.example` preenchido — ver §6)

---

## 4. Cloudflare Tunnel

### Caminho A — COM domínio na Cloudflare (produção)
1. Zero Trust → **Networks → Tunnels → Create a tunnel** (tipo *Cloudflared*).
2. Copie o **token** do túnel → cole em `CLOUDFLARE_TUNNEL_TOKEN` no `.env`.
3. Em **Public Hostname**, aponte `api.SEU-DOMINIO.com` → `http://backend:8080` (nome do serviço na rede do compose).
4. O serviço `cloudflared` do compose já roda `tunnel run` com esse token.

### Caminho B — SEM domínio (staging rápido)
Use um **quick tunnel** efêmero (URL aleatória `*.trycloudflare.com`, muda a cada restart). Rode na VPS, fora do compose, só para testar:
```bash
docker run --rm --network answer_edge cloudflare/cloudflared:latest \
  tunnel --no-autoupdate --url http://backend:8080
```
Ele imprime uma URL pública. Use-a como base da API no frontend de staging. **Não** serve para produção (efêmera e rate-limited).

---

## 5. Frontend na Cloudflare Pages

1. Cloudflare → **Workers & Pages → Create → Pages → Connect to Git** → repositório.
2. Build:
   - Framework preset: **Angular**
   - Build command: `npm run build -- --configuration production`
   - Build output: `frontend/dist/<nome-do-app>/browser` (confira o caminho real em `frontend/angular.json`)
   - Root directory: `frontend`
3. A URL será `https://SEU-PROJETO.pages.dev` → use em `CORS_ALLOWED_ORIGINS` e `APP_BASE_URL` do backend.
4. Aponte o `apiBaseUrl` do `environment.prod.ts` para a URL da API (túnel/domínio). Quando houver domínio, troque por `https://api.SEU-DOMINIO.com`.

---

## 6. Secrets — onde gerar e onde colar

Dois destinos: **(A) `.env` na VPS** (runtime do backend) e **(B) GitHub → Settings → Secrets** (pipeline de deploy).

### A) `.env` na VPS (a partir de `.env.prod.example`)

| Variável | Prioridade (soft-launch) | Onde obter |
|----------|--------------------------|------------|
| `DATASOURCE_URL/USERNAME/PASSWORD` | **Obrigatório** | Neon → Connection Details (string **direta**, `?sslmode=require`) |
| `JWT_SECRET` | **Obrigatório** | Gerar: `openssl rand -base64 64` |
| `CORS_ALLOWED_ORIGINS` | **Obrigatório** | URL do Pages (`https://SEU-PROJETO.pages.dev`) |
| `CLOUDFLARE_TUNNEL_TOKEN` | **Obrigatório** (caminho A) | Cloudflare Zero Trust → Tunnels |
| `GOOGLE_CLIENT_ID` | Recomendado | Google Cloud Console → Credentials (OAuth client de prod) |
| `BREVO_API_KEY` | Recomendado | Brevo → SMTP & API → API Keys |
| `MAIL_FROM` / `MAIL_FROM_NAME` | Recomendado | Remetente verificado no Brevo |
| `APP_BASE_URL` | Recomendado | URL do Pages (links dos e-mails) |
| `R2_ACCOUNT_ID` | Recomendado | Cloudflare → R2 → account id |
| `R2_ACCESS_KEY_ID` / `R2_SECRET_ACCESS_KEY` | Recomendado | R2 → Manage API Tokens (Object Read & Write) |
| `R2_BUCKET` | Recomendado | Nome do bucket (`answer-questions`) |
| `R2_PUBLIC_BASE_URL` | Recomendado | URL pública do bucket (r2.dev no staging) |
| `BILLING_WEBHOOK_SECRET` | **Desligado** | Só ao ligar Asaas produção |
| `ASAAS_API_KEY` / `ASAAS_SUCCESS_URL` | **Desligado** | Só ao ligar Asaas produção |

> **Mínimo para subir:** `DATASOURCE_*`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`. Sem `BREVO_*` o cadastro
> não envia confirmação; sem `R2_*` as imagens de questão não carregam — por isso são "recomendados" mesmo no free.

### B) GitHub Secrets (workflow `deploy.yml`)

| Secret | Valor |
|--------|-------|
| `VPS_HOST` | IP/host da VPS |
| `VPS_USER` | usuário SSH |
| `VPS_SSH_KEY` | chave **privada** SSH (a pública fica no `~/.ssh/authorized_keys` da VPS) |
| `VPS_DEPLOY_DIR` | caminho do compose na VPS (ex.: `/home/usuario/answer`) |

`GITHUB_TOKEN` do push no GHCR é automático (não precisa criar).

---

## 7. Primeiro deploy

```bash
# na VPS, em ~/answer, com docker-compose.yml + .env prontos:
docker login ghcr.io          # se o pacote GHCR estiver privado (PAT com read:packages)
docker compose pull
docker compose up -d
docker compose ps             # backend deve ficar "healthy"
docker compose logs -f backend
```

Deploys seguintes são **automáticos**: push na `main` → CI (testes) → `deploy.yml` builda a imagem, publica no GHCR e roda `docker compose pull && up -d` na VPS via SSH.

---

## 8. Smoke test pós-deploy

- [ ] `GET /actuator/health` → `{"status":"UP"}` (via túnel/domínio)
- [ ] Frontend Pages abre e fala com a API (sem erro de CORS no console)
- [ ] Cadastro → chega o e-mail de confirmação (se Brevo ligado)
- [ ] Abrir um simulado com imagem → a imagem carrega da CDN do R2
- [ ] Login → dashboard carrega dados reais
- [ ] Flyway aplicou todas as migrations (log `org.flywaydb` sem erro; `ddl-auto: validate` não reclama)

---

## 9. Antes de virar público (quando o domínio existir)

Estas ficam **pendentes** até fechar a marca/domínio — não bloqueiam o staging:

- [ ] Registrar o domínio (recomendado: **Cloudflare Registrar**, preço de custo) e adicionar a zona na Cloudflare
- [ ] Túnel nomeado com `api.DOMINIO` (Caminho A) no lugar do quick tunnel
- [ ] Custom domain no Pages (`app.DOMINIO`) e no R2 (`cdn.DOMINIO`)
- [ ] **Brevo:** autenticar o domínio (SPF, DKIM, DMARC) para os e-mails não caírem em spam
- [ ] Fechar a **Fase 2.1 na borda:** WAF, Turnstile (cadastro/login/reset), rate limiting por rota, CSP/HSTS/`frame-ancestors`
- [ ] **Asaas produção** (quando ligar cobrança): chaves de prod + `BILLING_WEBHOOK_SECRET` + URL fixa do webhook (`api.DOMINIO/api/billing/webhook/asaas`)
- [ ] **Sentry** (frontend + backend) e healthcheck externo
- [ ] Observabilidade da Fase 9 (Prometheus/Loki/Grafana) para acender as séries/logs do Dashboard admin

---

## 10. Rollback

```bash
# fixe uma tag por SHA em vez de :latest e volte a imagem anterior
# BACKEND_IMAGE=ghcr.io/primaldevsdevs/projectanswer-backend:sha-XXXXXXX no .env
docker compose pull backend && docker compose up -d backend
```
As migrations Flyway são **forward-only** — um rollback de imagem não desfaz migration. Se uma migration nova quebrar, corrija com uma `V{n+1}` (nunca edite aplicada).
