# Fase 8 — Gamificação + Economia de Moedas — Modelagem

> **Status:** design aprovado (decisões travadas em 2026-06-15) · **Versão alvo:** pós-0.10.0
> Documento de modelagem para implementação. Migrations a partir de **V29**.

## Regras de negócio (decididas pelo dono do produto)

1. **Reset de desafios:** a cada **5 horas** (parametrizável), via **job agendado**, fuso **America/Sao_Paulo**.
2. **Ranking:** **global**, **semanal** e **mensal**. Desempate por **quantidade de moedas** (parametrizável).
3. **Economia Free × Premium:**
   - **Premium:** simulados 100% liberados, **custo 0**; filtros da Roleta liberados.
   - **Free:** cada simulado custa **150 moedas** (parametrizável); Roleta **sem filtros** (filtro é recurso Premium).
4. **Moedas (Free) são ganhas por:** Roleta (acertos — já existe), **desafios e conquistas**, **login diário**; e **compradas** com dinheiro (mesmo gateway — Asaas).
5. **Saldo insuficiente ao iniciar simulado:** **bloquear (HTTP 402)** + CTA **comprar moedas** (seção de pacotes na tela de Planos).
6. **Parâmetros editáveis no Admin** (tabela `app_settings`, em runtime, sem deploy).

---

## 1. Parâmetros editáveis — `app_settings` + Admin

Em vez de `@ConfigurationProperties` estático, os parâmetros ficam em tabela e são editáveis na tela **Admin → Configurações**.

```sql
CREATE TABLE app_settings (
  key         VARCHAR(80) PRIMARY KEY,
  value       VARCHAR(255) NOT NULL,
  value_type  VARCHAR(20)  NOT NULL,   -- INT | STRING | BOOL | ENUM
  description VARCHAR(255),
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_by  VARCHAR(255)
);

-- Seeds (Fase 8)
INSERT INTO app_settings (key, value, value_type, description) VALUES
  ('gamification.timezone',                    'America/Sao_Paulo', 'STRING', 'Fuso para janelas de desafio/ranking'),
  ('gamification.challenge.reset_interval_hours','5',               'INT',    'Intervalo de reset dos desafios (horas)'),
  ('gamification.ranking.tiebreaker',          'COINS',             'ENUM',   'COINS | STREAK | LAST_ACTIVITY | NAME'),
  ('gamification.ranking.page_size',           '50',                'INT',    'Tamanho de página do ranking'),
  ('gamification.simulado.free_cost_coins',    '150',               'INT',    'Custo em moedas por simulado (usuário Free)'),
  ('gamification.roleta.filters_premium_only', 'true',              'BOOL',   'Filtros da Roleta exclusivos do Premium');
```

- `SettingsService` — getters tipados (`getInt`, `getBool`, `getEnum`) com **cache em memória** invalidado ao salvar.
- Endpoints admin: `GET /api/admin/settings`, `PUT /api/admin/settings` (somente ADMIN; auditado).
- Front: aba **Configurações** do `/admin` ganha o bloco "Economia & Gamificação" ligado a esses endpoints.

---

## 2. Reset de desafios — job "roller"

Como o intervalo é editável em runtime, o job **não** usa `fixedRate` fixo. Ele tica frequentemente e rola a janela conforme o valor atual.

- `@Scheduled(fixedDelay = 60_000)` `ChallengeCycleRoller`:
  1. Lê `reset_interval_hours` e `timezone` do `SettingsService`.
  2. Se o ciclo ativo expirou (`ends_at <= now`), marca `active=false` e cria um novo (`started_at=now`, `ends_at=now + interval`).
  3. Progresso "zera" porque `user_challenges` referencia o novo `cycle_id` (criado lazy no 1º evento do usuário).
- **Prod multi-instância:** envolver com **ShedLock** (lock distribuído) para um único nó rolar o ciclo.

```sql
CREATE TABLE challenges (
  challenge_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code         VARCHAR(60) UNIQUE NOT NULL,
  title        VARCHAR(120) NOT NULL,
  description  VARCHAR(255),
  metric       VARCHAR(40) NOT NULL,   -- ANSWER_QUESTIONS | CORRECT_ANSWERS | FINISH_SIMULADOS | ROLETA_SESSIONS | XP_EARNED | STREAK_DAYS
  goal         INTEGER NOT NULL,
  reward_xp    INTEGER NOT NULL DEFAULT 0,
  reward_coins INTEGER NOT NULL DEFAULT 0,
  active       BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE challenge_cycles (
  cycle_id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  started_at TIMESTAMPTZ NOT NULL,
  ends_at    TIMESTAMPTZ NOT NULL,
  active     BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX uq_challenge_cycle_active ON challenge_cycles(active) WHERE active;

CREATE TABLE user_challenges (
  id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id         UUID NOT NULL REFERENCES users(user_id),
  challenge_id    UUID NOT NULL REFERENCES challenges(challenge_id),
  cycle_id        UUID NOT NULL REFERENCES challenge_cycles(cycle_id),
  progress        INTEGER NOT NULL DEFAULT 0,
  completed_at    TIMESTAMPTZ,
  reward_credited BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE (user_id, challenge_id, cycle_id)
);
```

- `ChallengeService.onEvent(userId, metric, amount)` — chamado pelos pontos de evento (responder questão, finalizar simulado, sessão de roleta, ganhar XP, atualizar streak). Incrementa progresso do ciclo atual; ao bater a meta, credita recompensa (XP + moedas) **idempotente** (`reward_credited`).
- Recompensa **auto-creditada** (sem botão "coletar").

```
GET /api/challenges
→ {
  "cycleEndsAt": "2026-06-15T18:00:00-03:00",
  "items": [ { "code", "title", "description", "metric", "goal", "progress", "completed": false, "rewardXp", "rewardCoins" } ]
}
```

Front: `modules/desafios` sai do placeholder (cards com barra de progresso + tempo restante do ciclo).

---

## 3. Ranking — global + semanal + mensal

Ranking por período exige XP ganho **dentro** da janela → **ledger de XP** (hoje o `XpService` só loga).

```sql
CREATE TABLE xp_transactions (
  id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    UUID NOT NULL REFERENCES users(user_id),
  amount     INTEGER NOT NULL,
  reason     VARCHAR(60) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_xp_tx_user_date ON xp_transactions(user_id, created_at);
```

- **GLOBAL** → `user_progress.xp` (total).
- **WEEKLY / MONTHLY** → `SUM(amount)` de `xp_transactions` desde o início da semana/mês (fuso BR).
- **Desempate** → `SettingsService.get('gamification.ranking.tiebreaker')` (default `COINS` → `user_progress.coins DESC`).

```
GET /api/ranking?period=GLOBAL|WEEKLY|MONTHLY&page=0&size=50
→ {
  "period": "WEEKLY",
  "items": [ { "rank": 1, "userId", "name", "hasAvatar", "level", "xp", "coins", "streak", "isCurrentUser": false } ],
  "me":    { "rank": 87, ... },
  "page": 0, "size": 50, "totalItems": 1234
}
```

Front: `modules/ranking` real — abas **Global / Semana / Mês**, posição do usuário fixada.

---

## 4. Moedas — ledger, saldo, fontes e gastos

### 4.1 Ledger + saldo
`user_progress.coins` = saldo em cache; verdade/histórico no ledger:

```sql
CREATE TABLE coin_transactions (
  id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       UUID NOT NULL REFERENCES users(user_id),
  amount        INTEGER NOT NULL,        -- + crédito / - débito
  type          VARCHAR(40) NOT NULL,    -- PURCHASE | SIMULADO_SPEND | ROLETA_REWARD | CHALLENGE_REWARD | ACHIEVEMENT_REWARD | DAILY_LOGIN | REFUND | ADMIN_ADJUST
  reference     VARCHAR(120),            -- examId / attemptId / paymentId / challengeCode...
  balance_after INTEGER NOT NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_coin_tx_user_date ON coin_transactions(user_id, created_at DESC);
```

`CoinService.credit/debit` atômico (saldo + ledger na mesma transação; recusa saldo negativo).

### 4.2 Fontes de moeda (Free)
- **Roleta:** acertos × 4 ao finalizar/abandonar (já existe — passa a registrar em `coin_transactions` tipo `ROLETA_REWARD`).
- **Desafios:** `reward_coins` ao completar (`CHALLENGE_REWARD`).
- **Conquistas:** `reward_coins` no `AchievementEngine` (`ACHIEVEMENT_REWARD`).
- **Login diário:** bônus de moedas no `XpService.dailyLogin` (`DAILY_LOGIN`) — além do bônus de XP atual.

### 4.3 Gasto — simulados (Free × Premium)
No `POST /api/exams/{examId}/attempts` (`AttemptService`):
- **Premium** → cria a tentativa, custo 0.
- **Free** → debita `simulado.free_cost_coins` (150). **Saldo insuficiente → HTTP 402** `{ error: "INSUFFICIENT_COINS", required, balance }`; front abre modal "Você precisa de X moedas" com CTA → seção de pacotes em `/planos`.
- Cobrança **por tentativa nova**. **Retomar** tentativa `IN_PROGRESS` é grátis (já paga). Falha após débito → `REFUND`.
- `isPremium` via `PlanResolverService` (assinatura ativa).

### 4.4 Gate do filtro da Roleta
- **Free** → sem filtros (Prova/Dificuldade ocultos no front **e** ignorados no backend).
- **Premium** → filtros ativos.
- Enforço em `PlanFeatureService.canUseRoletaFilters(user)` lendo `roleta.filters_premium_only`.

### 4.5 Compra de moedas (habilitar na tela de Planos)
```sql
CREATE TABLE coin_packages (
  package_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code       VARCHAR(40) UNIQUE NOT NULL,
  name       VARCHAR(80) NOT NULL,
  coins      INTEGER NOT NULL,
  bonus      INTEGER NOT NULL DEFAULT 0,
  price      NUMERIC(10,2) NOT NULL,
  active     BOOLEAN NOT NULL DEFAULT TRUE,
  position   INTEGER NOT NULL DEFAULT 0
);
```

Pagamento **pelo mesmo gateway (Asaas)**, porém **cobrança avulsa** (não assinatura):
- `POST /api/billing/coins/checkout {packageId, provider}` → pagamento único Asaas (payment link `chargeType=DETACHED`), `externalReference = userId|packageId|COINS`.
- Webhook **existente** (`/api/billing/webhook/asaas`): `AsaasWebhookTranslator` ganha o ramo `COINS` → em `PAYMENT_CONFIRMED/RECEIVED`, credita `coins + bonus` (`PURCHASE`), idempotente por `paymentId`.
- Abstração `PaymentProvider` ganha `createOneTimeCheckout(...)` (Mock credita na hora; Asaas usa link avulso).

```
GET  /api/coin-packages                    → pacotes ativos (tela de Planos)
POST /api/billing/coins/checkout           → { checkoutUrl, provider }
GET  /api/coins/balance                    → { coins }
GET  /api/coins/transactions?page=&size=   → histórico
```

Front: seção "Pacotes de moedas" da tela de Planos sai de "Em breve" → cards reais com checkout. Admin pode CRUD de pacotes (futuro próximo).

---

## 4-bis. Corações (vidas) — gate da Roleta para Free

Mecânica de vidas **por usuário** (hoje as vidas eram por sessão e o gate vivia desligado):

- **Máximo:** 5 (parametrizável — `gamification.hearts.max`).
- **Quem gasta:** apenas **Free**. **Premium** não perde corações (roleta ilimitada).
- **Perda:** cada **erro** na roleta → −1 coração, até 0.
- **Recarga:** a cada ciclo (`gamification.hearts.reset_interval_hours`, default 5h), recompõe os corações que faltam até o máximo. Janela **por usuário** (`user_progress.hearts_reset_at`): no 1º gasto após estar cheio, agenda `hearts_reset_at = now + interval`; o job de recarga (ou cálculo lazy na leitura) reabastece quando `now >= hearts_reset_at`.
- **Esgotou (0 corações):** o front leva para **/planos** com a mensagem *"Assine o Premium para continuar ou aguarde"* + **contador regressivo em tempo real** até `hearts_reset_at` (vindo do backend).

Persistência: reutiliza `user_progress.lives` (saldo) + nova coluna `user_progress.hearts_reset_at TIMESTAMPTZ`.

Backend:
- `HeartsService`: `consumeOnWrongAnswer(user)` (só Free), `refillIfDue(user)` (lazy na leitura + job), `status(user)` → `{ lives, max, resetAt, secondsToReset }`.
- Roleta: no erro, se Free, debita coração (em vez do `livesRemaining` por sessão); resposta inclui `heartsBlocked` + `resetAt`.
- `GET /api/roleta/hearts` (ou incluído no `submitAnswer` e no perfil/topbar) expõe `{ lives, max, resetAt, secondsToReset }`.
- Job de recarga roda junto do roller de ciclos (mesmo `@Scheduled`), reabastecendo quem está `due`.

Front: HUD da roleta usa os corações reais; ao zerar, redireciona para `/planos?reason=hearts` com countdown alimentado por `secondsToReset`.

Settings novos: `gamification.hearts.max=5`, `gamification.hearts.reset_interval_hours=5`.

## 5. Motor de conquistas
`AchievementEngine` avaliado nos eventos (finalizar simulado/roleta/streak): desbloqueia em `user_achievements` + credita `xp_reward` e `reward_coins` (idempotente). As 24 conquistas já estão seedadas.

---

## 6. Migrations (sequência)
| Versão | Conteúdo |
|--------|----------|
| V29 | `app_settings` (+ seeds da Fase 8) |
| V30 | `challenges` + `challenge_cycles` + `user_challenges` |
| V31 | `xp_transactions` |
| V32 | `coin_transactions` |
| V33 | `coin_packages` (+ seed de pacotes) |
| V34 | seed de desafios + (se preciso) `reward_coins` em `achievements` |

---

## 7. Ordem de implementação sugerida
1. **Fundação:** `app_settings` + `SettingsService` + endpoints/admin (desbloqueia os parâmetros).
2. **Moedas:** `coin_transactions` + `CoinService` (refatora créditos da roleta/login para o ledger).
3. **Gate de simulado** (402) + **gate de filtro da roleta** (premium).
4. **Compra de moedas** (coin_packages + checkout avulso Asaas + webhook COINS + tela Planos).
5. **Desafios** (tabelas + roller + service de eventos + tela).
6. **XP ledger + Ranking** (global/semanal/mensal + tela).
7. **AchievementEngine** (desbloqueio automático).
8. **Testes** de cada etapa.

## 8. Pontos de atenção
- **ShedLock** no roller para prod multi-instância.
- Idempotência: recompensas (`reward_credited`), compra (`paymentId`), refund de simulado.
- Migração de saldo: ao introduzir o ledger, lançar um `ADMIN_ADJUST` inicial = saldo atual de cada usuário (para o ledger bater com `user_progress.coins`).
- Webhook avulso e recorrente compartilham a mesma rota; o ramo é decidido pelo sufixo do `externalReference` (`|COINS` vs assinatura).
