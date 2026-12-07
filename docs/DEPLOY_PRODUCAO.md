# Deploy de Produção — Sapiamente (status)

> **Primeiro deploy público realizado em 2026-07-19/20.** Este documento é o retrato do ambiente de
> produção: o que está no ar, onde, e o que ainda falta. Para o **fluxo de deploy do dia a dia**
> (feature → prod) veja `FLUXO_DEPLOY_DEV_PROD.md`; para o **provisionamento do zero**, `DEPLOY_RUNBOOK.md`.

## 🌐 Ambiente no ar

| Camada | Onde | Detalhe |
|--------|------|---------|
| **Frontend** | `https://sapiamente.com` (+ `www`) | Cloudflare Workers (static assets), build Git-connected na `main` |
| **API** | `https://api.sapiamente.com` | Cloudflare Tunnel → container backend na VPS (origem sem porta exposta) |
| **Backend** | VPS Hostinger KVM (Campinas/SP), Docker Compose | imagem `ghcr.io/primaldevsdevs/projectanswer-backend`, perfil `prod` |
| **Banco** | Neon `sapiamente-prod-sp` (`frosty-cake-64209031`), **sa-east-1 (São Paulo)**, PG 17 | Flyway aplica as migrations no boot |
| **Imagens** | `https://cdn.sapiamente.com` | Cloudflare R2, bucket `sapiamente-questions` |
| **E-mail** | Brevo | `no-reply@sapiamente.com` (validado: confirmação + boas-vindas) |
| **Pagamento** | `MockPaymentProvider` | **soft-launch grátis** — Asaas de produção desligado, ninguém é cobrado |

**Coordenadas:**
- Repositório `primaldevsdevs/projectAnswer`, branch de produção **`main`**.
- VPS: `root@<IP-DA-VPS>`, deploy em `/root/answer` (`docker-compose.yml` + `.env`).
  O IP real não fica no repositório: está no secret `VPS_HOST` do GitHub (e no seu `~/.ssh/config`).
- Túnel Cloudflare (Zero Trust): `sapiamente-prod` → hostname `api.sapiamente.com` → `http://backend:8080`.
- Chave SSH de deploy gerada em `~/.ssh/id_ed25519` (a pública já está no `authorized_keys` da VPS; a
  privada será o secret `VPS_SSH_KEY`).

---

## ✅ O que foi feito (2026-07-19/20)

**Infra e secrets**
- Banco de produção no Neon. Criado 1º em **us-east-2 (Ohio)** e depois **migrado para sa-east-1 (São
  Paulo)** — a VPS está em Campinas e o round-trip ao banco caiu de **~145 ms → ~14 ms** (`/api/plans`
  de ~770 ms → ~90 ms). O projeto de Ohio foi **deletado**.
- `.env` de produção na VPS com todos os segredos: Neon (string **direta**, não pooler), `JWT_SECRET`,
  `CORS_ALLOWED_ORIGINS` (`sapiamente.com` + `www`), Brevo, R2, token do Cloudflare Tunnel.
- VPS provisionada: Docker + Compose, firewall só SSH, `docker-compose.yml` + `.env` em `/root/answer`.
- Cloudflare Tunnel (`api.sapiamente.com`), R2 + domínio `cdn.sapiamente.com`, Brevo (API key + remetente).

**Frontend**
- Corrigido o build de produção: `angular.json` não tinha `fileReplacements`, então o bundle prod assava o
  `environment.ts` de **dev** (`localhost:8080`). Adicionado o replacement + `environment.prod.ts` completo
  (`api.sapiamente.com`, `cdnBaseUrl`, `googleClientId`).
- Publicado via **Cloudflare Workers static assets** (`frontend/wrangler.jsonc`, `not_found_handling:
  single-page-application` para o roteamento SPA). Domínios `sapiamente.com` + `www` anexados ao Worker.

**Backend — 3 bugs que só apareciam no perfil `prod`** (dev usa `ddl-auto=none`, test `create-drop`;
o `prod` nunca tinha subido):
1. `logback-spring.xml`: `<if>` (janino) do appender loki4j **dentro de `<root>`** invalidava a config e
   abortava o boot. `<if>` movido para fora, envolvendo o `<root>` inteiro.
2. `application-prod.yml`: `ddl-auto` `validate` → **`none`**. O schema usa `NUMERIC` onde o Java usa
   `double` (ex.: `exam_attempts.percentage`) — proposital e válido em runtime, mas o `validate` reprova.
   Flyway é a fonte de verdade do schema.
3. `MockPaymentProvider`: `@Profile` passou a incluir **`prod`** — no soft-launch sem `ASAAS_API_KEY` não
   havia nenhum `PaymentProvider` e o contexto quebrava. Asaas segue `@Primary` quando a key existir.

**Validação (smoke test em produção)**
- Cadastro e-mail/senha → **e-mail de confirmação enviado pelo Brevo** ✅
- Login Google → conta criada + **e-mail de boas-vindas pelo Brevo** ✅ (após adicionar as origens/redirect
  URIs de `sapiamente.com` no client OAuth do Google)
- `GET /api/plans` e `/actuator/health` → 200; imagens `cdn.sapiamente.com` respondendo.

**Admin**
- `primaldevsdevs@gmail.com` promovido a **ADMIN** no banco de SP (a migration V25 só concede se a conta já
  existir no boot; como o login é posterior, foi feito o grant manual). É preciso **relogar** para o token
  carregar a claim.

**Deploy (contexto)** — o **GitHub Actions estava em outage** durante o deploy, então a imagem do backend
foi **buildada na própria VPS** a partir do fonte (via `git archive` + `scp` + `docker build`), sem passar
pelo pipeline. O `git push` funcionou normalmente; só a API do GitHub (runs/secrets/pacotes) estava fora.

---

## ⏳ O que falta (pendências)

### 1. Deploy automático (CI/CD) — ✅ **CONCLUÍDO (2026-07-20)**
Pipeline no ar: **push/merge na `main` → CI (testes) → Deploy (backend): build → GHCR → SSH na VPS
(`docker compose pull && up`) → Flyway migra; frontend: Cloudflare Workers**. O que foi feito:
- [x] **GitHub Secrets** `VPS_HOST`/`VPS_USER`/`VPS_SSH_KEY` cadastrados via `gh` (o `VPS_DEPLOY_DIR` ficou
      desnecessário — o `deploy.yml` usa `cd /root/answer` fixo).
- [x] Pacote **GHCR público** (a VPS puxa a imagem oficial sem auth).
- [x] `deploy.yml` corrigido: `docker/setup-buildx-action` (cache `type=gha`) + `script_stop: true` + `cd`
      fixo (o `${{ secrets.VPS_DEPLOY_DIR }}` vinha malformado → `cd: too many arguments` → deploy no-op).
- [x] Pipeline validado ponta a ponta: o deploy automático **recriou o container** e o Flyway aplicou a V63.

### 2. Pagamento (Asaas produção) — ✅ **LIGADO (2026-07-20)**
Cobrança real ativa (assinaturas + Loja de moedas). O que foi feito:
- [x] `ASAAS_API_KEY` de produção + `BILLING_WEBHOOK_SECRET` no `.env` da VPS (com escape `$`→`$$` da chave —
      o `$` inicial era interpretado pelo Docker Compose e a chave chegava vazia).
- [x] Webhook cadastrado + **reativado via API** (estava desligado/interrompido no painel); token = servidor.
- [x] Site cadastrado no painel Asaas (o callback do checkout exige domínio) + blindagem no `AsaasApi`.
- [x] Checkout Pix validado ponta a ponta (assinatura ativa via webhook). `plans.billing_cycle` enum→varchar (V63).

### 3. Autenticação e e-mail (reputação)
- [ ] **Brevo**: autenticar o domínio `sapiamente.com` (SPF, DKIM, DMARC) para os e-mails não caírem em spam.
- [ ] **Google OAuth**: se for usar `www.sapiamente.com`, adicionar as origens/redirect URIs do `www`;
      publicar a **tela de consentimento** (hoje pode estar em "Testing") antes de abrir ao público.

### 4. Domínio
- [ ] Decidir o **`sapiamente.com.br`**: redirecionar para o `.com` (recomendado) **ou** torná-lo domínio de
      1ª classe (aí incluir no CORS, nas origens Google e no `environment.prod.ts`).

### 5. Observabilidade e segurança de borda (Fase 9 / 2.1)
- [ ] Subir a stack **Prometheus/Loki/Grafana** na VPS e preencher `PROMETHEUS_URL`/`LOKI_URL` no `.env`
      (acende as séries/logs do Dashboard admin). Obter os **DSNs do Sentry** (backend + frontend).
- [ ] Endurecer a borda: WAF, Turnstile (cadastro/login/reset), rate limiting por rota, healthcheck externo
      (Cloudflare Health Checks), hardening do `/actuator/prometheus`.

### 6. Débitos técnicos menores
- [ ] Restaurar `ddl-auto: validate` no futuro **exigiria reconciliar** entidade × coluna (`double` × `NUMERIC`)
      em várias tabelas — opcional; `none` + Flyway é seguro.
- [ ] Remover o backup `/root/answer/.env.bak-ohio` da VPS quando não for mais necessário.
- [ ] O primeiro build do CI (v0.52.0) havia falhado por **infra do GitHub** (não código) — a suíte passa
      localmente; revalidar quando o Actions voltar.

---

## 🔧 Operação rápida

```bash
# saúde
curl -s https://api.sapiamente.com/actuator/health          # {"status":"UP"}

# estado / logs na VPS
ssh root@<IP-DA-VPS> "cd /root/answer && docker compose ps"
ssh root@<IP-DA-VPS> "cd /root/answer && docker compose logs --tail=60 backend"

# deploy manual (enquanto o CI não estiver ligado): rebuild na VPS
#   git archive HEAD backend | scp -> extrair -> docker build -> docker compose up -d
# (ver FLUXO_DEPLOY_DEV_PROD.md, seção "Deploy manual / de emergência")
```

> **Enquanto o deploy automático não estiver ligado**, um `docker compose pull` na VPS pode **regredir**
> para uma imagem antiga/inexistente no GHCR. Use o rebuild manual (acima) para publicar mudanças, até o
> item 1 das pendências ser concluído.

---

## Endurecimento do acesso à VPS (auditoria 2026-11-02, A5)

O que já está no repositório:
- `deploy.yml`/`ci.yml` usam actions **fixadas por SHA de commit** (não por tag móvel) e o CI roda com
  `permissions: contents: read`.
- `deploy.yml` passa `fingerprint: ${{ secrets.VPS_HOST_FINGERPRINT }}` ao `ssh-action` (anti-MITM). Enquanto o
  secret não existir a verificação é pulada.

O que precisa ser feito fora do código (nesta ordem):
1. **Fingerprint:** na sua máquina, `ssh-keyscan -t ed25519 <IP-DA-VPS> | ssh-keygen -lf -` e cadastre o valor
   depois de `SHA256:` no secret `VPS_HOST_FINGERPRINT`. Confira o valor pelo console da Hostinger
   (`ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub`) antes de confiar nele.
2. **Usuário `deploy`:** `adduser --disabled-password deploy && usermod -aG docker deploy`; mova o projeto para
   `/home/deploy/answer` (ou dê a ele acesso a `/root/answer`), copie a chave pública do Actions para o
   `authorized_keys` dele e troque o secret `VPS_USER` para `deploy` (e o `cd` do `deploy.yml`).
   Obs.: o grupo `docker` equivale a root na prática; o ganho é não expor login root por SSH.
3. **SSH:** em `/etc/ssh/sshd_config`, `PermitRootLogin no` (ou `prohibit-password`) e
   `PasswordAuthentication no`; `systemctl reload ssh`. Instale `fail2ban`.
4. **GitHub:** branch protection em `main` (exigir o CI verde e PR) e deixar o pacote GHCR privado (antes, `docker login ghcr.io` na VPS com um PAT só `read:packages`, senão o `docker compose pull` falha).
