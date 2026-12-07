# Deploy e Observabilidade — Passo a Passo

> **Objetivo:** colocar a Plataforma de Simulados em produção com o backend protegido pela Cloudflare, frontend no Cloudflare Pages, banco no Neon, deploy automático via GitHub Actions e observabilidade com Sentry + Actuator.
>
> **Arquitetura final:**
>
> ```
> Usuário → Cloudflare (borda obrigatória)
>               ├─ Pages ............ Frontend Angular (estático)
>               └─ Tunnel ........... Backend Spring Boot (Docker na VPS Hostinger)
>                                          ├─ PostgreSQL (Neon)
>                                          └─ R2 (imagens — futuro)
> ```
>
> **Princípio:** o backend **nunca** expõe portas públicas. Toda entrada passa pela Cloudflare via Cloudflare Tunnel.

Marque cada passo conforme concluir. Os artefatos de infra já estão no repositório (`backend/Dockerfile`, `docker-compose.yml`, `.env.prod.example`, `.github/workflows/`).

---

## Visão geral das etapas

1. [Pré-requisitos](#1-pré-requisitos)
2. [Domínio na Cloudflare](#2-domínio-na-cloudflare)
3. [Banco de dados (Neon) de produção](#3-banco-de-dados-neon-de-produção)
4. [VPS Hostinger — preparar o servidor](#4-vps-hostinger--preparar-o-servidor)
5. [Cloudflare Tunnel — expor o backend com segurança](#5-cloudflare-tunnel--expor-o-backend-com-segurança)
6. [Secrets de produção na VPS (.env)](#6-secrets-de-produção-na-vps-env)
7. [Asaas — chaves de produção e webhook](#7-asaas--chaves-de-produção-e-webhook)
8. [E-mail transacional (Brevo) — obrigatório](#8-e-mail-transacional-brevo--obrigatório)
9. [Imagens das questões (Cloudflare R2)](#9-imagens-das-questões-cloudflare-r2)
10. [GitHub — secrets do repositório (CI/CD)](#10-github--secrets-do-repositório-cicd)
11. [Primeiro deploy do backend](#11-primeiro-deploy-do-backend)
12. [Frontend no Cloudflare Pages](#12-frontend-no-cloudflare-pages)
13. [Segurança de borda (fecha a Fase 2.1)](#13-segurança-de-borda-fecha-a-fase-21)
14. [Observabilidade — onde os dados aparecem](#14-observabilidade--onde-os-dados-aparecem)
15. [Checklist final de validação](#15-checklist-final-de-validação)

---

## 1. Pré-requisitos

- [ ] Conta na **Cloudflare** (gratuita serve para começar)
- [ ] Um **domínio** (registrado em qualquer lugar; vamos apontar os nameservers para a Cloudflare)
- [ ] **VPS Hostinger** ativa, com acesso SSH (IP, usuário e senha/chave)
- [ ] Conta no **Neon** com o projeto de produção
- [ ] Conta no **Asaas** com a conta de produção aprovada
- [ ] Acesso de admin ao repositório no **GitHub** (`primaldevsdevs/projectAnswer`)
- [ ] (Opcional, recomendado) Conta no **Sentry**

> **Convenção de domínios deste guia** (troque `seudominio.com` pelo seu):
> - Frontend: `https://app.seudominio.com`
> - Backend/API: `https://api.seudominio.com`

---

## 2. Domínio na Cloudflare

1. No painel da Cloudflare → **Add a site** → digite `seudominio.com`.
2. Escolha o plano **Free**.
3. A Cloudflare mostrará **2 nameservers** (ex.: `xxx.ns.cloudflare.com`).
4. No registrador do domínio, troque os nameservers pelos da Cloudflare.
5. Aguarde a propagação (de minutos a algumas horas). O status no painel vira **Active**.
6. Em **SSL/TLS** → modo de criptografia → selecione **Full (strict)**.

- [ ] Domínio ativo na Cloudflare com SSL Full (strict)

---

## 3. Banco de dados (Neon) de produção

> Detalhes completos em `.claude/rules/DATABASE_SETUP.md`. Use sempre a connection string **DIRETA** (não o pooler) com Spring Boot.

1. No Neon, crie (ou selecione) o **projeto/branch de produção**.
2. Em **Connection Details**, copie a string `postgresql://...` **direta**.
3. Converta para JDBC:
   - prefixe `jdbc:`
   - remova `USER:PASSWORD@` do host
   - garanta `?sslmode=require` no final

   Resultado:
   ```
   jdbc:postgresql://ep-xxx.REGION.aws.neon.tech/DBNAME?sslmode=require
   ```
4. Guarde `DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD` (vão para o `.env` da VPS no passo 6).

> As migrations Flyway (V1…V35) rodam automaticamente no primeiro boot do backend. Em `prod` o `ddl-auto` é `validate` — o schema é criado/migrado pelo Flyway, não pelo Hibernate.

- [ ] Connection string JDBC de produção pronta

---

## 4. VPS Hostinger — preparar o servidor

Acesse a VPS por SSH:

```bash
ssh root@SEU_IP_DA_VPS
```

### 4.1 Instalar Docker + Compose plugin

```bash
# Atualizar
apt-get update && apt-get upgrade -y

# Docker (script oficial)
curl -fsSL https://get.docker.com | sh

# Verificar
docker --version
docker compose version
```

### 4.2 Criar usuário de deploy (recomendado, evita usar root)

```bash
adduser deploy
usermod -aG docker deploy
# A partir daqui, conecte como: ssh deploy@SEU_IP
```

### 4.3 Criar a pasta de deploy e copiar os arquivos

```bash
mkdir -p /home/deploy/answer
cd /home/deploy/answer
```

Copie para essa pasta (via `scp` da sua máquina, ou criando à mão):
- `docker-compose.yml` (do repositório)
- `.env` (criado no passo 6 a partir de `.env.prod.example`)

```bash
# Exemplo, rodando NA SUA MÁQUINA:
scp docker-compose.yml deploy@SEU_IP:/home/deploy/answer/
```

- [ ] Docker e Docker Compose instalados
- [ ] Usuário `deploy` no grupo `docker`
- [ ] Pasta `/home/deploy/answer` criada com `docker-compose.yml`

---

## 5. Cloudflare Tunnel — expor o backend com segurança

O túnel liga a VPS à Cloudflare **sem abrir portas** no firewall da VPS.

1. Painel Cloudflare → **Zero Trust** → **Networks** → **Tunnels** → **Create a tunnel**.
2. Tipo **Cloudflared** → nomeie (ex.: `answer-vps`) → **Save**.
3. A Cloudflare mostra um **token do túnel** (string longa). **Copie** — é o `CLOUDFLARE_TUNNEL_TOKEN` do `.env` (passo 6).
   > Não precisa rodar o comando de instalação que a tela sugere — o `cloudflared` sobe como container pelo `docker-compose.yml`.
4. Na aba **Public Hostnames** do túnel → **Add a public hostname**:
   - **Subdomain:** `api`
   - **Domain:** `seudominio.com`
   - **Type:** `HTTP`
   - **URL:** `backend:8080`  ← nome do serviço na rede do compose
5. **Save**.

Isso cria automaticamente o registro DNS `api.seudominio.com` apontando para o túnel.

- [ ] Túnel criado e token copiado
- [ ] Public hostname `api.seudominio.com → http://backend:8080` configurado

---

## 6. Secrets de produção na VPS (.env)

Na pasta `/home/deploy/answer` da VPS, crie o `.env` a partir do template:

```bash
cd /home/deploy/answer
# cole o conteúdo de .env.prod.example e preencha:
nano .env
```

Preencha todos os campos (modelo em `.env.prod.example`):

```env
BACKEND_IMAGE=ghcr.io/primaldevsdevs/projectanswer-backend:latest

DATASOURCE_URL=jdbc:postgresql://ep-xxx.REGION.aws.neon.tech/DBNAME?sslmode=require
DATASOURCE_USERNAME=...
DATASOURCE_PASSWORD=...

JWT_SECRET=<gere uma string aleatória longa — veja abaixo>
JWT_ISSUER=answer-platform
JWT_AUDIENCE=answer-app
GOOGLE_CLIENT_ID=<seu client id OAuth ou "disabled">

BILLING_WEBHOOK_SECRET=<gere uma string aleatória — passo 7>
ASAAS_API_KEY=<chave de produção do Asaas — passo 7>
ASAAS_BASE_URL=https://api.asaas.com/v3
ASAAS_SUCCESS_URL=https://app.seudominio.com/planos?checkout=success

CORS_ALLOWED_ORIGINS=https://app.seudominio.com

CLOUDFLARE_TUNNEL_TOKEN=<token do passo 5>
```

Gerar segredos fortes (`JWT_SECRET`, `BILLING_WEBHOOK_SECRET`):

```bash
openssl rand -base64 48
```

> **Segurança:** o `.env` fica **só na VPS**, nunca no Git (já está no `.gitignore`). Proteja o arquivo:
> ```bash
> chmod 600 /home/deploy/answer/.env
> ```

- [ ] `.env` preenchido e com permissão 600 na VPS

---

## 7. Asaas — chaves de produção e webhook

1. No Asaas (conta de **produção**) → **Integrações** → **API** → copie a **chave de produção** → `ASAAS_API_KEY`.
2. Defina o `BILLING_WEBHOOK_SECRET` (a mesma string aleatória que você colocou no `.env`).
3. No Asaas → **Webhooks** → cadastre a URL fixa:
   ```
   https://api.seudominio.com/api/billing/webhook/asaas
   ```
   - No header de autenticação do webhook, use o token `asaas-access-token` = valor de `BILLING_WEBHOOK_SECRET`.
   - Assine os eventos de pagamento/assinatura (PAYMENT_CONFIRMED, PAYMENT_RECEIVED, PAYMENT_OVERDUE, etc.).
4. `ASAAS_BASE_URL` em produção é `https://api.asaas.com/v3` (o sandbox é `api-sandbox.asaas.com`).

- [ ] Chave de produção do Asaas no `.env`
- [ ] Webhook de produção cadastrado com a URL fixa e o token

---

## 8. E-mail transacional (Brevo) — obrigatório

> **✅ Implementado.** `BrevoEmailProvider` (API REST transacional do Brevo) já existe. Ele entra automaticamente **sempre que `BREVO_API_KEY` estiver preenchida** (dev OU prod) — mesmo padrão do `AsaasPaymentProvider`. Sem a chave, segue o `MockEmailProvider` (loga no console). Em prod, basta preencher a chave + remetente + `APP_BASE_URL` abaixo. Os links dos e-mails usam `APP_BASE_URL` (não mais `localhost`). Falta apenas a **conta Brevo + domínio autenticado** (passos 8.1–8.2).

### 8.1 Conta e chave
1. Crie conta no **Brevo** (ex-Sendinblue).
2. **SMTP & API** → **API Keys** → gere uma chave → guarde como `BREVO_API_KEY` (vai no `.env`).

### 8.2 Domínio de envio + autenticação (SPF / DKIM / DMARC)
Sem isso os e-mails caem em spam (exigência da Fase 2 do roadmap).
1. No Brevo → **Senders, Domains & Dedicated IPs** → **Domains** → adicione `seudominio.com`.
2. O Brevo gera os registros **DKIM** e o **SPF**. Adicione-os como **DNS records na Cloudflare** (DNS → Records):
   - `SPF` (TXT): inclui `include:spf.brevo.com`
   - `DKIM` (TXT/CNAME, conforme o Brevo indicar)
   - `DMARC` (TXT em `_dmarc.seudominio.com`): comece com `v=DMARC1; p=none; rua=mailto:postmaster@seudominio.com`
3. Aguarde o Brevo validar o domínio (fica "Authenticated").
4. Defina um remetente verificado (ex.: `no-reply@seudominio.com`).

### 8.3 Variáveis no `.env` da VPS
Acrescente ao `.env` (passo 6):
```env
BREVO_API_KEY=<chave do passo 8.1>
MAIL_FROM=no-reply@seudominio.com
MAIL_FROM_NAME=Answer
# Base usada para montar os links dos e-mails (hoje o mock usa localhost:4200)
APP_BASE_URL=https://app.seudominio.com
```

### 8.4 Código — ✅ implementado
- `BrevoEmailProvider` (`shared/email/brevo/`) implementa `EmailProvider` via API REST transacional do Brevo (`POST /v3/smtp/email`, header `api-key`).
- Ativa via `BrevoEnabledCondition` quando `platform.email.brevo-api-key` existe (**dev OU prod**); `@Primary` vence o Mock. Sem chave, fica o Mock.
- Links configuráveis por `APP_BASE_URL` (config `platform.email.app-base-url`). Falhas de envio são logadas e **não** derrubam cadastro/login/reset.

- [ ] Conta Brevo + API key
- [ ] Domínio autenticado (SPF + DKIM + DMARC na Cloudflare)
- [ ] Variáveis no `.env`
- [x] `BrevoEmailProvider` implementado e testado (`BrevoEmailProviderTest`, 5 casos)

---

## 9. Imagens das questões (Cloudflare R2)

> **Estado atual:** as imagens das questões ficam no **Cloudflare R2** (S3-compatível, AWS SDK S3 v2). O upload admin de provas (`POST /api/admin/provas/{id}/images`) **persiste** cada arquivo em `questions/<nome>` no bucket e registra em `question_assets`; a leitura é **pública pela CDN** (o frontend resolve `|img|CODIGO|` → `${R2_PUBLIC_BASE_URL}/questions/CODIGO.jpg`, sem proxy no backend). A antiga integração com Google Drive foi **removida**. Para PROD basta preencher as variáveis `R2_*` e conectar um domínio público ao bucket.

### 9.1 Criar o bucket R2
1. Cloudflare → **R2** → **Create bucket** (ex.: `answer-questions`).
2. **R2 → Manage R2 API Tokens** → crie um token com permissão de leitura/escrita → guarde `Access Key ID` e `Secret Access Key`.
3. Anote o **Account ID** (endpoint S3 do R2: `https://<ACCOUNT_ID>.r2.cloudflarestorage.com`).
4. Para servir via CDN: **R2 → Settings → Public access** → conecte um **domínio público** (ex.: `cdn.seudominio.com`) — assim as imagens são servidas direto pela Cloudflare.

### 9.2 Variáveis no `.env` da VPS
```env
R2_ACCOUNT_ID=...
R2_ACCESS_KEY_ID=...
R2_SECRET_ACCESS_KEY=...
R2_BUCKET=answer-questions
R2_PUBLIC_BASE_URL=https://cdn.seudominio.com
```

### 9.3 Integração R2 (já implementada)
- Cliente S3 (AWS SDK v2) apontando para o endpoint do R2 (`R2StorageService`, `modules/storage`; config `platform.r2.*`). Sem credenciais, fica em **no-op**.
- **Servir:** sem proxy no backend — o frontend (`ImageUrlService`) resolve as URLs direto para `${R2_PUBLIC_BASE_URL}/questions/CODIGO.jpg` (servido pela CDN).
- **Persistir:** `AdminProvaService` envia cada `images[]` para `questions/<nome>` no R2 (validação por magic bytes) e grava a chave em `question_assets` (migration V39).
- > Avatares (`user_avatars`, BYTEA no banco) são independentes — seguem no banco.

- [ ] Bucket R2 + token + domínio público (CDN)
- [ ] Variáveis `R2_*` no `.env`

---

## 10. GitHub — secrets do repositório (CI/CD)

No GitHub → repositório → **Settings** → **Secrets and variables** → **Actions** → **New repository secret**. Cadastre:

| Secret | Valor |
|---|---|
| `VPS_HOST` | IP público da VPS |
| `VPS_USER` | `deploy` |
| `VPS_SSH_KEY` | **chave privada SSH** (conteúdo do arquivo) com acesso ao usuário `deploy` |
| `VPS_DEPLOY_DIR` | `/home/deploy/answer` |

> `GITHUB_TOKEN` já existe automaticamente — o workflow o usa para publicar no GHCR. Não precisa criar.

### Gerar a chave SSH para o deploy

Na sua máquina:
```bash
ssh-keygen -t ed25519 -C "github-deploy" -f deploy_key
# copie a PÚBLICA para a VPS (autoriza o login):
ssh-copy-id -i deploy_key.pub deploy@SEU_IP
# o conteúdo de deploy_key (PRIVADA) vai no secret VPS_SSH_KEY
```

### Permitir o GHCR como pacote privado

Na primeira publicação a imagem nasce privada. Garanta que a VPS consiga puxá-la:
- Opção A (simples): torne o pacote **público** em GitHub → Packages → `projectanswer-backend` → Package settings → Change visibility.
- Opção B (privado): na VPS, faça `docker login ghcr.io` com um Personal Access Token (scope `read:packages`).

- [ ] 4 secrets cadastrados no GitHub
- [ ] Chave pública autorizada na VPS / chave privada no secret
- [ ] Acesso ao pacote do GHCR resolvido (público ou login na VPS)

---

## 11. Primeiro deploy do backend

O `deploy.yml` dispara automaticamente **após o CI passar na `main`**. No primeiro deploy, a imagem ainda não existe na VPS, então faça o boot inicial manualmente:

1. Garanta que `docker-compose.yml` e `.env` estão em `/home/deploy/answer`.
2. Faça o commit/push dos artefatos de infra (isso dispara CI → CD, que builda e publica a imagem no GHCR).
3. Na VPS, suba os serviços:
   ```bash
   cd /home/deploy/answer
   docker compose pull
   docker compose up -d
   docker compose ps          # backend deve ficar "healthy"
   docker compose logs -f backend
   ```
4. Valide a saúde **interna** (na VPS):
   ```bash
   docker compose exec backend curl -fsS http://localhost:8080/actuator/health
   # esperado: {"status":"UP"}
   ```
5. Valide a saúde **externa** (pela Cloudflare):
   ```
   https://api.seudominio.com/actuator/health
   ```

> A partir daqui, todo push na `main` que passar no CI faz `docker compose pull backend && up -d` sozinho via SSH.

- [ ] Backend `healthy` na VPS
- [ ] `https://api.seudominio.com/actuator/health` responde `{"status":"UP"}`

---

## 12. Frontend no Cloudflare Pages

1. Cloudflare → **Workers & Pages** → **Create application** → **Pages** → **Connect to Git** → selecione o repositório.
2. Configurações de build:
   - **Framework preset:** Angular
   - **Build command:** `npm ci && npm run build -- --configuration production`
   - **Build output directory:** `frontend/dist/frontend/browser`
     > Confirme o caminho real após o build (Angular 17+ usa `dist/<projeto>/browser`). Ajuste se necessário.
   - **Root directory:** `frontend`
3. **Apontar o frontend para o backend.** Hoje `frontend/src/environments/environment.prod.ts` tem `apiUrl: '/api'` (relativo — pressupõe mesma origem). Como o backend fica no subdomínio `api.seudominio.com`, **ajuste antes do deploy**:
   ```ts
   // frontend/src/environments/environment.prod.ts
   export const environment = {
     production: true,
     apiUrl: 'https://api.seudominio.com/api',
   };
   ```
   > É por isso que o backend precisa de CORS liberado para `https://app.seudominio.com` (passo 6, `CORS_ALLOWED_ORIGINS`). Alternativa sem CORS (mesma origem) exigiria um Worker/Function de proxy na Cloudflare — mais complexo; o subdomínio + CORS é o caminho recomendado.
4. Após o primeiro build, em **Custom domains** → adicione `app.seudominio.com`.
5. Confirme que `CORS_ALLOWED_ORIGINS` no `.env` da VPS inclui `https://app.seudominio.com` (passo 6).

- [ ] Pages buildando e publicando por push na `main`
- [ ] `app.seudominio.com` ativo e consumindo `api.seudominio.com`
- [ ] CORS liberado para o domínio do frontend

---

## 13. Segurança de borda (fecha a Fase 2.1)

Na Cloudflare, para a zona `seudominio.com`:

- [ ] **SSL/TLS:** Full (strict) — já feito no passo 2
- [ ] **WAF:** Security → ative os Managed Rules
- [ ] **Rate limiting** nas rotas sensíveis: `/api/auth/login`, `/api/auth/register`, `/api/auth/forgot-password`, `/api/billing/webhook/*`
- [ ] **Turnstile:** criar um widget e integrar nos formulários de cadastro/login/reset (frontend)
- [ ] **Headers de resposta** (Transform Rules ou no backend): `Content-Security-Policy`, `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `frame-ancestors`
- [ ] Confirmar que **o IP da VPS não é acessível direto** (só via túnel). Como não publicamos portas no compose, já está fechado a nível de container; opcionalmente bloqueie no firewall da Hostinger tudo exceto SSH.

---

## 14. Observabilidade — onde os dados aparecem

> **Conceito-chave:** observabilidade ≠ painel Admin. São **dois planos diferentes**, não confundir:
>
> | | **Observabilidade** | **Painel Admin (`/admin`)** |
> |---|---|---|
> | Mostra | saúde *técnica*: erros, latência, uptime, picos 4xx/5xx | dados de *negócio*: usuários, provas, moedas, planos, receita |
> | Dados vêm de | telemetria da app/borda | seu PostgreSQL (Neon) |
> | Você vê em | **no dashboard da ferramenta** (sentry.io, Cloudflare) | **no seu próprio sistema** (telas que você construiu) |
> | Para quem | dev/ops | admin do produto |
>
> O "Dashboard" do admin (hoje mockado) deve ser alimentado por **queries no seu banco** — não por ferramenta de observabilidade. **Mantenha os dois separados.**

**Cada ferramenta usa um modelo diferente — instalar lib vs. ver no painel deles:**

| Ferramenta | Precisa de lib no projeto? | Onde você visualiza |
|---|---|---|
| **Sentry** | ✅ Sim — SDK no front e no back. A lib só captura e **envia** os erros. | **No dashboard do Sentry** (sentry.io). Você não constrói tela. |
| **Cloudflare** (Analytics/WAF/Logs) | ❌ Não — tudo passa pela borda. | **No painel da Cloudflare.** Zero código. |
| **Actuator** | ✅ Já está no projeto. | Não tem dashboard próprio — **expõe** `/actuator/*` para outras ferramentas consumirem (healthcheck, ou Prometheus+Grafana no futuro). |
| **Logs estruturados** | ✅ Já existem (JSON). | Logs do container na VPS; opcionalmente enviados a Cloudflare Logs / Grafana Loki. |

### 14.1 Actuator (já incluso)
- `/actuator/health` (público) e `/actuator/info`. Usado pelo healthcheck do container e do Cloudflare.
- [ ] (Opcional) Cadastrar um **Health Check** externo na Cloudflare (Traffic → Health Checks) ou UptimeRobot apontando para `https://api.seudominio.com/actuator/health`.

### 14.2 Sentry — backend (Spring Boot)
1. Crie um projeto Sentry do tipo **Java/Spring Boot** → copie o **DSN**.
2. Quando tiver o DSN, peça a integração (adicionar `sentry-spring-boot-starter` no `pom.xml` + `sentry.dsn` via env `SENTRY_DSN` no `.env`/compose).
- [ ] DSN do backend obtido

### 14.3 Sentry — frontend (Angular)
1. Crie um projeto Sentry do tipo **Angular** → copie o **DSN**.
2. Quando tiver o DSN, peça a integração (`@sentry/angular` + init no `main.ts`, DSN via variável de build do Pages).
- [ ] DSN do frontend obtido

### 14.4 Alertas
- [ ] Cloudflare: notificações para picos de **4xx/5xx** e ataques
- [ ] Sentry: alertas de erro por e-mail/Slack
- [ ] (Backend) os logs já marcam eventos de segurança (`rate_limit_exceeded`, login, reset, webhook); centralizar em Cloudflare Logs/Loki é um próximo passo

### 14.5 (Opcional) Mostrar saúde dentro do Admin
Se quiser 1–2 indicadores técnicos no painel admin (ex.: "sistema online", "erros nas últimas 24h"), dá para consumir o `/actuator/health` ou a **API do Sentry** e exibir numa tela. **Não recomendado no início** — o dashboard das ferramentas já cobre isso, e o admin deve focar em dados de negócio.

---

## 15. Checklist final de validação

- [ ] `https://api.seudominio.com/actuator/health` → `{"status":"UP"}`
- [ ] `https://app.seudominio.com` carrega e faz login (JWT funcionando)
- [ ] Cadastro/login passam pelo Turnstile e pelo rate limiting
- [ ] **E-mail real chega** (confirmação de cadastro / reset) via Brevo, sem cair em spam
- [ ] **Imagens das questões aparecem** (servidas pelo R2/CDN)
- [ ] Iniciar/finalizar um simulado de ponta a ponta
- [ ] Compra de plano (Asaas produção) → webhook ativa a assinatura
- [ ] Push na `main` dispara CI verde → CD publica imagem → VPS atualiza sozinha
- [ ] Erros aparecem no Sentry (forçar um erro de teste)
- [ ] Headers de segurança presentes (testar em securityheaders.com)

---

## Referência rápida — variáveis e secrets

| Onde | Nome | Para quê |
|---|---|---|
| VPS `.env` | `DATASOURCE_URL/USERNAME/PASSWORD` | Banco Neon |
| VPS `.env` | `JWT_SECRET` | Assinatura dos tokens |
| VPS `.env` | `BILLING_WEBHOOK_SECRET` | Validar webhook Asaas |
| VPS `.env` | `ASAAS_API_KEY` / `ASAAS_BASE_URL` / `ASAAS_SUCCESS_URL` | Pagamentos |
| VPS `.env` | `CORS_ALLOWED_ORIGINS` | Liberar o frontend |
| VPS `.env` | `CLOUDFLARE_TUNNEL_TOKEN` | Túnel cloudflared |
| VPS `.env` | `BREVO_API_KEY` / `MAIL_FROM` / `MAIL_FROM_NAME` / `APP_BASE_URL` | E-mail transacional (Brevo) |
| VPS `.env` | `CF_R2_ACCOUNT_ID` / `CF_R2_ACCESS_KEY_ID` / `CF_R2_SECRET_ACCESS_KEY` / `CF_R2_BUCKET` / `CF_R2_PUBLIC_BASE_URL` | Imagens no R2 |
| VPS `.env` | `SENTRY_DSN` (futuro) | Erros do backend |
| GitHub Secrets | `VPS_HOST/VPS_USER/VPS_SSH_KEY/VPS_DEPLOY_DIR` | Deploy SSH |
| Cloudflare Pages | base URL da API | Frontend → backend |

> Dúvidas sobre o banco: `.claude/rules/DATABASE_SETUP.md`. Sobre monetização/Asaas: `.claude/rules/MONETIZACAO.md` e `PROGRESSO.md` (Fase 3).
