# Auditoria de Segurança + Investigação da Taxa de Erro — Sapiamente

> **Data:** 2026-11-02 · **Base:** `main` @ `f7c9ce0` (v1.35.0) + branch `feature/app-mobile` (só o cliente HTTP do app)
> **Método:** leitura de código (backend Spring Boot, frontend Angular, infra/CI, observabilidade), em três frentes paralelas, com cada achado de severidade ALTA/CRÍTICA re-verificado manualmente no código antes de entrar aqui. Nada foi executado contra produção.
> **Fora do escopo (não visível no repositório):** regras WAF/Zero Trust da Cloudflare, firewall/SSH da VPS, `.env` e `docker-compose.yml` mantidos à mão na VPS, módulo Google Play Billing (branch não mergeada), visibilidade do pacote GHCR e branch protection (API bloqueada nesta sessão).

---

## 0. Resumo executivo

O sistema tem uma base de segurança bem acima da média para o estágio (tokens hasheados, rotação de refresh com detecção de reuso, ownership checado nos fluxos principais, uploads validados por magic bytes, SQL parametrizado, headers de segurança, segredos fora do código). Os problemas encontrados são, sobretudo, **lacunas de aplicação das regras no servidor** (o cliente é confiado onde não deveria) e **uma configuração de produção faltando** que anula o rate limiting.

**Os 5 que importam agora (ordem de prioridade):**

| # | Achado | Impacto | Esforço |
|---|--------|---------|---------|
| 1 | `TRUSTED_PROXIES` não configurado em produção → rate limit por IP vira **limite global do site** (login 5/min, cadastro 3/min, refresh 30/min, `/api/events` 30/min para *todos* os visitantes) | Disponibilidade: usuários legítimos recebem 429 em horário de pico; logout espúrio; e é a hipótese mais forte para a taxa de erro de 25% | Baixo (1 env var + 1 linha de código ou `forward-headers-strategy`) |
| 2 | `POST /api/public/roleta/answer` é um **oráculo público de gabarito** para qualquer `questionId`, e `GET /api/public/roleta/questions` entrega o acervo sem login (limite de 10 só no `localStorage`) | Integridade de nota/TRI/rankings/paywall e extração do acervo inteiro em minutos | Médio |
| 3 | Recompensas "por assistir anúncio" (`adReward` no start, `unlock-score`, `/api/ads/reward/*`) e "dobrar power-up" **sem verificação server-side** | Paywall Premium da nota anulado; moedas/corações grátis (itens vendidos por dinheiro) | Médio (AdMob SSV) |
| 4 | Trilha: `trilhaId` arbitrário + questão fora da trilha + gates Premium/XP só na listagem + provas `DRAFT` servidas | Farm ilimitado de XP/moedas/power-ups → topo da Liga, compra de corações, vouchers | Médio |
| 5 | **Refresh token é aceito como access token** (`Bearer <refresh>`) — revogação/rotação não vale para ele por até 24h | Token roubado sobrevive a logout e a reset de senha | Baixo (claim `typ`) |

---

## 1. Taxa de erro de 25% em produção

### 1.1 Como a "taxa de erro" é calculada (depende de onde você leu o número)

| Fonte | Fórmula | Conta o quê |
|-------|---------|-------------|
| **Painel Admin → Visão geral** (`AdminDashboardService.system()`, linhas 150-219) | `(4xx + 5xx) / total`, **acumulado desde o último boot** (Micrometer em memória) | Todo 4xx que chega a um handler: **402** (paywall de moedas/corações — por design), 404, 409, 422, 400 (tempo esgotado etc.). **Exclui** `uri=UNKNOWN` (403 de token expirado/bot, 429 do rate limit — rejeitados antes do handler) e `/actuator/*` |
| **Grafana "Backend Overview"** | só `5xx / total` em janela de 5 min | Erros reais do servidor |
| **Cloudflare Analytics** | 4xx+5xx vistos pela borda | Inclui 403 do WAF, 429 do rate limit, **502/503 durante cada restart de deploy** (o `deploy.yml` faz `docker compose up -d` sem zero-downtime, e hoje houve 3 deploys) |

Três números com significados diferentes. **Se o 25% veio do painel admin**, uma fração relevante pode ser 4xx "esperados" (402 do gate econômico, 404 de `sessions/active`, 400 de resposta após o prazo) — e qualquer bot/erro de cliente vira **500** por causa do item 1.3. **Se veio do Grafana (5xx)**, é grave e precisa dos dados abaixo.

### 1.2 O dado que resolve a investigação

Rode na VPS (só leitura) e me envie a saída:

```bash
cd /root/answer && docker compose exec backend sh -c 'curl -s http://localhost:8080/actuator/prometheus' \
  | grep '^http_server_requests_seconds_count' | sort -t' ' -k2 -gr | head -60
```

Isso dá a contagem exata por `uri × status × method` desde o último boot. Com isso a causa sai sem adivinhação.

### 1.3 Causas confirmadas no código que inflam a taxa

**(a) Rate limit global — `RateLimitFilter.resolveIp()` + `TRUSTED_PROXIES` ausente** (ver C1). Atrás do túnel, `getRemoteAddr()` é sempre o IP do container `cloudflared`. Efeitos em cadeia:
- `POST /api/auth/refresh` 30/min para a base inteira → o refresh proativo do `SessionService` (90 s antes de expirar) e o `_refresh()` do app recebem 429 → no web `auth.logout()`, no app `onSessionExpired()`. **Usuário deslogado "do nada" + 429 contabilizado na Cloudflare.**
- `POST /api/events` 30/min para todos os visitantes anônimos (cada aba envia lote a cada 15 s) → com ~30 visitantes na landing/blog, o resto recebe 429 continuamente.
- `GET /api/public/blog/**` 60/min por artigo para o site inteiro; `POST /api/auth/login` 5/min em pico.

**(b) `GlobalExceptionHandler` transforma erro de cliente em 500** (`shared/exception/GlobalExceptionHandler.java:92-103`). O catch-all `Exception.class` engole `NoResourceFoundException` (rota inexistente — **404 vira 500**), `HttpMessageNotReadableException` (JSON malformado → 500), `MethodArgumentTypeMismatchException` (UUID inválido no path → 500), `MissingServletRequestParameterException`, `MaxUploadSizeExceededException`, `HttpMediaTypeNotSupportedException`, `ConstraintViolationException`, `DataIntegrityViolationException`. Cada um gera `log.error` com stack trace, evento no Sentry e **conta como 5xx no Grafana e no alerta `HighErrorRate5xx`**. Qualquer app mobile antigo chamando uma rota renomeada, ou scanner autenticado, vira 500.

**(c) Token expirado retorna 403, e o web só renova no 401** (`SecurityConfig` sem `authenticationEntryPoint` → `Http403ForbiddenEntryPoint`; `jwt.interceptor.ts:22` trata só `error.status === 401`). O app mobile já trata 401 **e** 403 (`api_client.dart`), o web depende 100% do refresh proativo. Aba que volta do sleep → 403 em rajada até o `SessionService` deslogar.

**(d) Rotação de refresh sem janela de tolerância** (`RefreshTokenService.rotate`, linhas 36-52). Duas abas abertas disparam o refresh proativo no mesmo segundo com o mesmo token → a segunda é tratada como roubo (`refresh_reuse_detected`), a família é revogada e **as duas abas deslogam**. O single-flight do `AuthService` é por aba, não cross-tab.

**(e) 4xx por design que o painel admin soma como erro:** 402 (`startAttempt` sem moedas, `submitAnswer` da Trilha sem corações desde a v1.32.0, `hearts/buy`), 400 (`submitAnswer` após o prazo), 404 (`GET /api/roleta/sessions/active` sem sessão — chamado no "Recomeçar"), 409 (cupom).

**(f) Deploys frequentes sem zero-downtime** — `cancel-in-progress: true` + `docker compose up -d`; a cada push na `main` o backend reinicia (hoje: v1.33, v1.34, v1.35) e o `cloudflared` devolve 502/503 por ~60 s (`start_period`). Conta na Cloudflare, não no Micrometer; e **zera o acumulado do painel admin**, então a taxa exibida reflete só a janela desde o último restart.

### 1.4 Correções (em ordem)

1. **`TRUSTED_PROXIES`** — ver C1. É a única que pode, sozinha, explicar 25%.
2. **Handlers específicos no `GlobalExceptionHandler`**: `NoResourceFoundException`→404, `HttpMessageNotReadableException`/`MethodArgumentTypeMismatchException`/`MissingServletRequestParameterException`/`ConstraintViolationException`→400, `MaxUploadSizeExceededException`→413, `HttpMediaTypeNotSupportedException`→415, `DataIntegrityViolationException`→409; só logar `error` com stack trace no catch-all restante.
3. **`authenticationEntryPoint` que devolve 401** para ausência/expiração de token (mantendo 403 para `AccessDeniedException`), e no `jwt.interceptor.ts` renovar também no 403 quando havia token — alinha web e app.
4. **Janela de tolerância de ~30 s na rotação** (aceitar o token recém-rotacionado dentro da janela, devolvendo o mesmo par novo) ou sincronizar o refresh entre abas via `BroadcastChannel`/`storage` event.
5. No painel admin, **separar 4xx "de negócio" (402/404/409/422) de erros reais** — ou pelo menos mostrar 5xx e 4xx em linhas distintas e excluir 402.
6. Deploy: `healthcheck` + `docker compose up -d --wait` e, quando possível, 2 réplicas com rolling (requer ShedLock nos jobs — ver I3).

---

## 2. Achados de segurança

Formato: **arquivo:linha** · evidência · exploração · correção. Severidade considera impacto em produção **hoje**.

### CRÍTICO

#### C1. Rate limit por IP colapsa num bucket global em produção
- `shared/security/RateLimitFilter.java:157-171`; `application.yml:108` (`trusted-proxies: ${TRUSTED_PROXIES:}`); `docker-compose.yml` e `.env.prod.example` **sem** `TRUSTED_PROXIES`.
- Com `trustedProxies` vazio, `resolveIp()` devolve `getRemoteAddr()` = IP interno do `cloudflared`. Toda requisição não autenticada partilha a chave `ip:<cloudflared>:<método>:<path>`.
- **Exploração:** 5 `POST /api/auth/login`/min (de qualquer lugar) → 429 para todo o site; 3 cadastros/min; 30 refresh/min para a base inteira → logouts; 5 `/api/contact`/min. Não precisa de atacante: tráfego normal já atinge. Simultaneamente, o rate limit deixa de proteger contra brute force por cliente.
- **Correção (duas opções):**
  - (a) `server.forward-headers-strategy: native` + `server.tomcat.remoteip.internal-proxies` cobrindo a sub-rede Docker (o default do Tomcat já cobre 10/8, 172.16/12, 192.168/16) → `getRemoteAddr()` passa a ser o IP real; ou
  - (b) `TRUSTED_PROXIES` com a faixa da rede `edge` e suporte a CIDR em `resolveIp()` (hoje é `Set.contains` exato — IP de container muda a cada recriação, então CIDR é obrigatório).
  - Em ambos: adicionar a env ao `docker-compose.yml` do repo **e ao da VPS** (lição do incidente de 2026-10-02), e um teste de fumaça pós-deploy com dois IPs distintos.

#### C2. Oráculo público de gabarito + extração anônima do acervo (Trilha-demo)
- `modules/roleta/PublicRoletaService.java:92-115` (`checkAnswer`: `findWithOptionsById(questionId)` sem filtro de `PUBLISHED`, devolve `correctOptionId`); `:56-77` (`getGuestQuestions`, até 20 por chamada, aleatórias de todo o acervo); `SecurityConfig.java:71` (`/api/public/**` permitAll); `RateLimitFilter` 30/min e 120/min; frontend `guest-roleta.component.ts:38` (`GUEST_LIMIT = 10` só no `localStorage`).
- **Exploração:** (1) aluno no meio de um simulado ou do Desafio do Dia pega o `questionId` e chama `POST /api/public/roleta/answer` → recebe a correta → quebra nota, TRI, rankings (Diário/Morte Súbita/Maratona/Liga) e o paywall. (2) Script anônimo: 600 questões/min em JSON plano (a cifra AES-GCM só é aplicada com o header `X-Accepts-Encrypted-Payload`) + gabarito via `/answer` — o acervo curado inteiro sai em minutos. A proteção de lote de 40 da v0.106.0 vale só para a Trilha autenticada.
- **Correção:** sessão de visitante no servidor (ID assinado com TTL e cota de 10), `checkAnswer` só para ids servidos naquela sessão e só de provas `PUBLISHED`, pool guest = subconjunto fixo pequeno (ex.: 30 questões "vitrine"), aplicar a cifra sempre em `/api/public/**`, rate limit por IP mais estrito (depende de C1).

#### C3. Recompensas de anúncio e "dobrar power-up" confiadas no cliente
- `modules/exams/AttemptController.java:33-34` + `AttemptService.java:109-121` (`adReward:true` → não cobra as 150 moedas); `AttemptService.java:496-508` (`unlockScoreWithAd` → `setScoreUnlockedAt`); `modules/ads/AdsService.java:112-233` (`consumeSimuladoStartReward`, `grantTrilhaReward`, `grantHeartsReward`, `consumeScoreUnlockReward` — este **sem limite diário**); frontend `roleta.component.ts:1095-1113` (`watchAdAndDouble` = `setTimeout(1200)` + `POST /powerups/grants/{id}/double`).
- **Exploração:** usuário Free via site ou `curl`: `{"adReward":true}` → 3 simulados grátis/dia; `POST /api/attempts/{id}/unlock-score` em toda tentativa → **vê a nota completa (feature Premium) sempre**; `/api/ads/reward/trilha` 20×/dia e `/api/ads/reward/hearts` a cada 5 min → moedas/corações grátis (itens vendidos por dinheiro). Rajadas concorrentes ainda furam o contador diário (count→insert sem lock).
- **Correção:** AdMob Server-Side Verification (callback assinado + nonce por usuário gravado antes do vídeo) para o app; no web não conceder recompensa a partir de flag do cliente; limite diário também em `consumeScoreUnlockReward`; `UNIQUE(user, tipo, nonce)` em `ad_reward_events`.

### ALTO

#### A1. Trilha: farm ilimitado de XP/moedas/power-ups e acesso a conteúdo Premium/travado/DRAFT
- `modules/roleta/RoletaService.java:452-485` (`startSession` aceita qualquer `trilhaId`, sem gate de plano/XP/seção); `:499-635` (`submitAnswer`: anti-replay só **dentro da sessão** — `existsBySessionIdAndQuestionId` —, questão não precisa pertencer à trilha, resposta devolve `correctOptionId`); `:212-235, 325-331` (gates calculados só em `getTrilhas`); `:391-437` + `RoletaController.java:64-72` (`getQuestionsForTrilha` nem recebe o principal); `:778-803` (power-up `reveal_answer` para qualquer `questionId`); `QuestionRepository.java:47-48, 70-72` (`findBySubjectWithOptions`/`findByExamTypeWithOptions` **sem** `e.status = 'PUBLISHED'`).
- **Exploração:** loop `POST /api/roleta/sessions {trilhaId:"farm-N"}` → `POST /sessions/{id}/answers` com o mesmo par (questão, correta) → `finish` → repetir. Dentro do rate limit por usuário (120/min) ≈ 900 XP e 500 moedas/min, mais progresso de nível e power-ups, e cada `endSession` atualiza streak e Liga (`LEAGUE_XP` é alimentado por `XpService.credit`). Free joga roleta Premium/`infinita:ENEM` direto pelo id. Provas em `DRAFT` (não revisadas) aparecem na Trilha.
- **Correção:** `assertTrilhaAccessible(user, trilhaId)` (existe? plano? XP? seção?) em `getQuestionsForTrilha` **e** `startSession`; em `submitAnswer` exigir que a questão pertença ao pool da trilha da sessão e não tenha sido respondida **no ciclo** (`findAllAnsweredQuestionIdsForUserAndTrilha` já existe); `reveal_answer` restrito à questão corrente; filtro `PUBLISHED` nas queries da Trilha, do Desafio Diário/Morte Súbita/Maratona (**A CONFIRMAR** nestes três) e em `startAttempt` (`AttemptService.java:78-79`).

#### A2. Refresh token é aceito como access token
- `shared/security/JwtService.java:42-48, 67-86` (`generateRefreshToken` usa o mesmo `buildToken`, sem claim de tipo); `JwtAuthenticationFilter.java:48-55` (valida só assinatura/iss/aud/exp/subject, nunca consulta `refresh_tokens`).
- **Exploração:** refresh (24 h) já rotacionado, revogado por logout ou por `revokeAllForUser` no reset de senha **continua autenticando** como `Authorization: Bearer <refresh>` até o `exp`. A detecção de reuso nunca dispara porque o atacante não chama `/refresh`.
- **Correção:** claim `typ: access|refresh` e rejeitar `typ != access` no filtro (ou refresh opaco aleatório não-JWT). Junto: `PATCH /api/users/me/password` deve chamar `revokeAllForUser` (`ProfileService.java:84-100` não chama; `resetPassword` chama).

#### A3. Corridas (double-spend / lost update) em moedas, corações, vouchers e cupons
- `shared/coins/CoinService.java:41-63` (read-modify-write), `shared/entity/UserProgress.java` (sem `@Version`), `UserProgressRepository.java:14` (sem `@Lock`), `shared/hearts/HeartsService.java:76-127`, `modules/coupons/CouponService.java:72-90` (`used_count++`), `AdsService.java:142-152`. `grep @Version|@Lock|PESSIMISTIC|FOR UPDATE` → **nenhuma ocorrência**.
- **Exploração:** 2-3 `POST /api/roleta/hearts/buy` (ou `POST /api/exams/{A}/attempts` + `{B}/attempts`) em paralelo com saldo para 1 → todas passam o `if (coins < amount)`, last-writer-wins → N compras pelo preço de 1. Créditos concorrentes se sobrescrevem (aluno perde moedas). `max_uses` do cupom estourado por usuários distintos.
- **Correção:** `UPDATE user_progress SET coins = coins - :v WHERE user_id = :id AND coins >= :v` (atômico, 402 se 0 linhas — mesmo padrão de `UserActivityDayRepository.claimIfNotClaimed`) ou `@Version` em `UserProgress`/`Coupon` com retry.

#### A4. MathJax de CDN sem versão fixa, sem SRI, e site sem CSP `script-src`
- `frontend/src/index.html:121` (`cdn.jsdelivr.net/npm/mathjax@3/es5/tex-chtml.js`, sem `integrity`); `frontend/public/_headers` (só `frame-ancestors`).
- **Exploração:** comprometimento do pacote/CDN = JS arbitrário em todas as páginas, incluindo `/admin`; com tokens em `localStorage` (M1) a sessão de ADMIN é roubada e persiste via refresh.
- **Correção:** fixar `mathjax@3.2.2` + `integrity`/`crossorigin` (ou empacotar `mathjax-full` no bundle); montar CSP com `script-src 'self' https://challenges.cloudflare.com https://pagead2.googlesyndication.com https://accounts.google.com …` e `connect-src` (api/cdn/sentry), começando em `Content-Security-Policy-Report-Only`.

#### A5. Pipeline de deploy: SSH como `root`, actions por tag móvel, sem fingerprint do host
- `.github/workflows/deploy.yml:58-72` (`appleboy/ssh-action@v1.0.3`, `cd /root/answer`, sem `fingerprint:`); `docs/DEPLOY_PRODUCAO.md:21,124` e `FLUXO_DEPLOY_DEV_PROD.md:36` (`root@<IP-DA-VPS>` — **IP real da origem commitado**); `docs/MIGRACAO_BANCO_VPS.md:29,79` (host/usuário do Neon legado).
- **Exploração:** a action de terceiro recebe `VPS_SSH_KEY`; tag reapontada (ataque tipo `tj-actions`) = root na VPS (banco, `.env` com Asaas/Brevo/R2/JWT). Sem host key pinada, MITM no runner. O IP real anula a premissa "origem sem acesso público" se o repo vazar.
- **Correção:** fixar todas as actions por SHA; usuário `deploy` com `sudo` restrito a `docker compose`; `fingerprint: ${{ secrets.VPS_HOST_FINGERPRINT }}`; branch protection em `main`; substituir IP/host por placeholders nos docs; `PermitRootLogin prohibit-password` + `fail2ban`; `permissions: contents: read` no `ci.yml`.

### MÉDIO

| # | Achado | Onde | Correção |
|---|--------|------|----------|
| M1 | Tokens em `localStorage`; **"Sair" não chama `POST /auth/logout`** (refresh continua válido) | `auth.service.ts:89-94, 134-135`; nenhum `auth/logout` no frontend | Chamar logout best-effort antes de limpar; médio prazo: refresh em cookie `HttpOnly; Secure; SameSite=Strict` |
| M2 | Turnstile: **bypass omitindo `Origin`** + fail-open em exceção de rede | `turnstile/TurnstileService.java:41-55`, `TurnstileApi.java:55-58` | Exigir para todo cliente web; fail-closed em login/cadastro; Play Integrity no app |
| M3 | Clientes HTTP de saída **sem timeout** (Asaas, Brevo, Turnstile, Prometheus, Loki) | `AsaasApi.java:30-34`, `BrevoApi.java:22-27`, `TurnstileApi.java:26-29`, `PrometheusQueryClient.java:28` | `spring.http.client.connect-timeout=3s`/`read-timeout=8s`; Turnstile/Brevo fora da transação |
| M4 | Mapa de buckets do rate limit **cresce sem limite** (chave inclui path real; regras com `*`/`**`) | `RateLimitFilter.java:33, 112-114` | Caffeine `expireAfterAccess` ou chave pelo `rule.pattern()` |
| M5 | `GlobalExceptionHandler` transforma 400/404/413/415 em **500 + stack trace** | `GlobalExceptionHandler.java:92-103` | Handlers específicos (ver §1.4 item 2) |
| M6 | AdSense carregado no boot para **todo visitante, antes do consentimento LGPD**, inclusive em `/auth/**` e para Premium (só os slots são gateados, Auto Ads não) | `app.ts:37`, `ads.service.ts:33-47`; `adsAllowed()` só em `blog-ads.ts` | `loadScript()` só com consentimento + plano Free resolvido + fora de `/auth` |
| M7 | Enumeração de e-mails (409 no cadastro; mensagens distintas no login para não-confirmado/suspenso; `resendConfirmation` sem checar verificado) | `AuthService.java:50-52, 100-108, 257-270` | Resposta uniforme + e-mail "você já tem conta" |
| M8 | `startAttempt` não exige prova `PUBLISHED` | `AttemptService.java:78-79` | `findByIdAndStatus(..., "PUBLISHED")` |
| M9 | Dados pessoais (nome completo, foto real, conquistas) **sem login** por UUID; público inclui menores | `RankingController.java:29`, `PublicPlayerController.java:24`, `PublicAvatarController.java:30` (`Cache-Control: public`) | Exigir login ou anonimizar (iniciais/apelido, sem foto) para visitantes |
| M10 | PDF de prova: imagens decodificadas **sem teto de dimensão** e sem limite de páginas (bomba de descompressão; só ADMIN, mas derruba o único nó) | `pdf/PdfExamExtractor.java:74-123, 306-336` | Rejeitar `w*h > 25M px` antes de `getImage()`, limitar páginas, extração com timeout |
| M11 | Key do objeto no R2 = nome do arquivo enviado → **sobrescrita silenciosa entre provas** e chars arbitrários (ADMIN) | `AdminProvaService.java:1158-1186` | Allowlist `^[A-Za-z0-9_-]{1,100}\.(jpg\|png\|webp)$`, prefixo por `exam_code`, 409 em overwrite de outra prova |
| M12 | Imagem do backend em **GHCR público** (jar do repo privado — engenharia reversa das proteções) — **A CONFIRMAR** visibilidade atual | `docs/DEPLOY_PRODUCAO.md:80`, `docker-compose.yml:21` | Pacote privado + PAT `read:packages` na VPS |
| M13 | `/actuator/prometheus` `permitAll` na app — a proteção depende só de regra na Cloudflare (**A CONFIRMAR**); `health.show-details: when-authorized` expõe DB/disco/pool a qualquer logado | `SecurityConfig.java:82`, `application.yml:146-149` | Restringir na app à rede interna; `show-details: never` ou `roles: ADMIN` |

### BAIXO

- **B1.** `DELETE /api/users/me` sem reautenticação (`ProfileController.java:49-54`). Pedir senha.
- **B2.** `GET /api/billing/coupons/{code}` (preview) sem rate limit → enumeração de cupons.
- **B3.** Tokens de reset/confirmação anteriores não invalidados ao gerar novo (`PasswordResetTokenStore.save`, `EmailConfirmationStore.save`).
- **B4.** E-mail case-sensitive sem normalização (`UserRepository.findByEmail` + `UNIQUE` sem `lower()`): `Ana@x.com` ≠ `ana@x.com`; login Google pode criar conta paralela.
- **B5.** E-mails (PII) em texto claro nos logs → Loki (`AuthService.java:80-268`, `ProfileService.java:48-91`, …). Logar `user_id`/hash.
- **B6.** Log forging no appender Loki (`logback-spring.xml:16-21`, `%msg` sem escape de `\n`; `ProfileService.java:62` loga `name` livre).
- **B7.** `jwt.interceptor.ts:11-15` anexa `Authorization` a qualquer URL (hoje todas são `apiUrl`, mas é frágil). Checar `startsWith(environment.apiUrl)`.
- **B8.** Backups: dump em claro em `/root/answer/backups` e upload ao R2 com a **mesma** credencial das imagens (`ops/backup/pg_backup.sh:12-40`); `aws-cli:latest`. Token separado só-escrita + cifrar (`age`).
- **B9.** Compose prod: `cloudflared:latest`, backend sem `cap_drop`/`no-new-privileges`; Prometheus/Loki/Alertmanager na mesma rede do `cloudflared` sem auth.
- **B10.** Stack de observabilidade **local** com `admin/admin` e portas em `0.0.0.0` (`docker-compose.observability.yml:11-70`).
- **B11.** `LIKE` sem escape de `%`/`_` nas buscas admin (`QuestionRepository.java:118-120`, `ExamRepository.java:28-29`) — parametrizado (sem SQLi), só custo.
- **B12.** `anonymousId`/`sessionId` do `/api/events` vêm do cliente → poluição do funil.
- **B13.** Avatar bloqueado contornável enviando o PNG do ícone como foto (`AvatarService.upload:42-44`).
- **B14.** Dependências (**conhecimento prévio — confirmar com `mvn dependency-check` / `npm audit`**): Boot 3.4.1 → Spring Security 6.4.2 (**CVE-2025-22228**, `BCryptPasswordEncoder.matches` com senhas > 72 chars — é o encoder do produto, `SecurityConfig.java:158`), Tomcat 10.1.34 (CVE-2025-48988 DoS multipart — só após auth ADMIN), PDFBox 3.0.3 (fixes de segurança em 3.0.4/3.0.5), **`h2` em escopo `runtime` vai para o jar de prod** (mover para `test`). Frontend (Angular 21.2.16, Sentry 10.65, apexcharts 5.14, lottie-web 5.13 `lottie_light`) sem CVE conhecida aplicável.

### INFO

- **I1.** Migrations V25/V74 concedem ADMIN por e-mail fixo (`primaldevsdevs@gmail.com`) — idempotente, sem janela prática; preferir `ADMIN_BOOTSTRAP_EMAIL` por env.
- **I2.** `PayloadEncryptionService`: chave = SHA-256 da passphrase que **está no bundle público** (`environment.prod.ts:25`). É ofuscação, não sigilo — coerente com o declarado; não tratar como segredo nem investir mais nela. Falhar o boot em `prod` se `PAYLOAD_ENCRYPTION_KEY` vier vazia (hoje vira `""`, não o default).
- **I3.** Jobs `@Scheduled` sem ShedLock (`HeartsRefillJob`, `LeagueResetJob`, `ProgressDigestJob`, `AnalyticsRetentionJob`, `SubscriptionExpiryJob`, `PushReminderJob`, `ExamReminderService`) — ok com 1 réplica; pré-requisito para rolling deploy.
- **I4.** `sentry.release` fixo em `platform-backend@0.33.0` (versão real 1.35.0) — eventos atribuídos à release errada.
- **I5.** `.env.prod.example` ainda cita Pages/Neon enquanto prod roda Workers/Postgres local — risco operacional já materializado antes.
- **I6.** `frontend/package-lock.json` rastreado apesar de `package-lock.json` no `.gitignore` raiz — remover a linha do `.gitignore`.
- **I7.** Webhooks Asaas: segredo estático + `MessageDigest.isEqual` + fail-closed em prod — OK; não há conferência de `payment.value` × preço do plano (considerar `GET /payments/{id}`).
- **I8.** Dev controllers (`/api/dev/rewards`, `/api/exam-events/dev`, `/api/push/dev`) são `@Profile("dev")` — não existem em prod. Todos os `/api/admin/**` têm `@PreAuthorize("hasRole('ADMIN')")`. Swagger desligado em prod. Nenhum segredo real, `.env`, `.pem` ou service-account commitado (`git ls-files` conferido; repo privado).

---

## 3. O que está bem feito (manter)

Refresh tokens persistidos só por hash, com família, rotação e detecção de reuso · tokens de reset/confirmação/troca de e-mail hasheados, uso único, TTL curto · revogação de sessões no reset de senha · suspensão de conta aplicada por requisição · JWT com `iss`/`aud`/`exp`/`jti` · ID token Google validado por JWKS+issuer+audience · ownership checado em tentativas, sessões da Trilha, Morte Súbita, Maratona, assinatura, power-up grants, push, revisão Leitner e recompensa diária (UPDATE condicional) · handoff app↔web com `SecureRandom` 32 bytes, TTL 2 min, uso único · webhook fail-closed e timing-safe · CORS explícito · SQL 100% parametrizado (`InsightsQueries` só interpola constantes internas) · uploads por magic bytes (sem SVG), capa do blog com key aleatória, content-type por detecção · Web Push com allowlist de hosts, `Redirect.NEVER`, timeout · `FormatTextPipe` e renderer Markdown do blog escapam tudo e validam URLs · MathJax com `ui/safe` · OAuth com `nonce` · `returnUrl` validado · Dockerfile multi-stage non-root, backend sem portas publicadas, Postgres isolado · Grafana prod só em localhost · workflows sem `pull_request_target` e sem interpolação de `github.event.*` em `run:`.

---

## 4. Plano de correção sugerido

**Semana 1 (sem redesign, maior retorno):**
1. `TRUSTED_PROXIES`/`forward-headers-strategy` (C1) — e validar o 429 no Prometheus depois.
2. Handlers no `GlobalExceptionHandler` (M5) + `authenticationEntryPoint` 401 + interceptor web tratando 403 (§1.4).
3. `typ` no JWT (A2) + `revokeAllForUser` na troca de senha.
4. `checkAnswer` público restrito à sessão guest + filtro `PUBLISHED` (C2).
5. Desligar `adReward`/`unlock-score`/`reward/*` no web até existir SSV (C3).

**Semana 2:**
6. Gates da Trilha no servidor + questão ∈ trilha + ciclo (A1).
7. Débito atômico de moedas/corações/cupons (A3).
8. MathJax pinado + CSP report-only (A4).
9. Deploy: SHA pinning, usuário `deploy`, fingerprint, docs sem IP (A5).

**Depois:** M1–M13 e BAIXOS conforme a tabela; bump de Spring Boot/PDFBox; `h2` → `test`; `npm audit`/`dependency-check` no CI.

---

## 5. Não revisado / a confirmar

Regras WAF/Zero Trust e bloqueio real de `/actuator/prometheus` na Cloudflare · firewall/SSH da VPS · conteúdo real do `.env` e do `docker-compose.yml` da VPS · visibilidade do pacote GHCR e branch protection · módulo Google Play Billing (branch não mergeada) · sorteio/pool de Desafio Diário/Morte Súbita/Maratona quanto a `DRAFT` · `WebPushCrypto` linha a linha · editor genérico de `app_settings` quanto a valores perigosos · CVEs: só por conhecimento prévio (sem rede).
