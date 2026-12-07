# Observabilidade — Fase 9

Instrumentação de métricas, logs e erros do backend/frontend. **Tudo funciona local**, sem depender de
produção. Sem a stack no ar, o sistema degrada graciosamente (o Dashboard admin cai no modo Micrometer-só).

## Componentes

| Camada | Ferramenta | Onde |
|--------|-----------|------|
| Métricas (instrumentação) | Micrometer + Actuator | backend — `/actuator/prometheus` |
| Coleta de métricas | Prometheus | `docker-compose.observability.yml` |
| Logs | Loki (via appender loki4j no backend) | idem |
| Painéis | Grafana (datasources + dashboard provisionados) | idem |
| Erros | Sentry | backend (`sentry-spring-boot-starter`) + frontend (`@sentry/angular`, lazy) |

## 1. Endpoints do backend (sempre ativos)

- `GET /actuator/health` — liveness (público)
- `GET /actuator/info` — build info (público)
- `GET /actuator/prometheus` — métricas no formato Prometheus (público **local**; ver hardening abaixo)
- `GET /actuator/metrics` — navegador de métricas do Micrometer

Todas as métricas levam a tag `application="platform-backend"`.

## 2. Subir a stack local (requer Docker)

```bash
# 1. Aponte o backend para a stack — em backend/.env:
PROMETHEUS_URL=http://localhost:9090
LOKI_URL=http://localhost:3100

# 2. Suba o backend (ele passa a PUSHar logs no Loki via loki4j):
cd backend && mvn spring-boot:run

# 3. Suba a stack:
docker compose -f docker-compose.observability.yml up -d

# 4. Acesse:
#    Grafana      → http://localhost:3001   (admin / admin)  — dashboard "Answer — Backend Overview"
#    Prometheus   → http://localhost:9090   (Status → Targets: platform-backend deve estar UP; /alerts)
#    Alertmanager → http://localhost:9093   (alertas disparados/agrupados)
#    Blackbox     → http://localhost:9115   (healthcheck externo: resultado das sondas)
```

O Prometheus raspa o backend no host via `host.docker.internal:8080`. O Grafana já vem com os
datasources (Prometheus/Loki) e o dashboard provisionados em `observability/`.

## 3. Como as flags do Dashboard admin acendem

`GET /api/admin/dashboard` devolve `system.timeSeriesAvailable` e `system.liveLogsAvailable`:

- **Sem** `PROMETHEUS_URL`/`LOKI_URL` (ou stack fora do ar) → flags `false`, o front mostra "Em breve".
- **Com** a stack no ar → o backend consulta o Prometheus (série de req/min dos últimos 60min) e o Loki
  (últimas 50 linhas), preenche `reqPerMinSeries`/`recentLogs` e liga as flags. O front renderiza o
  gráfico de área e o stream de logs.

A consulta é resiliente: qualquer falha (timeout, serviço fora) devolve vazio e mantém as flags `false`
— nunca quebra o dashboard.

## 4. Sentry

- **Backend:** `SENTRY_DSN` vazio → SDK desativado (no-op). Preenchido → captura exceções e logs `ERROR`.
  Config em `application.yml` (`sentry.*`): environment, release, `traces-sample-rate`, `send-default-pii: false`.
- **Frontend:** `environment.sentryDsn` vazio → o SDK **nem é carregado** (import dinâmico lazy; fica fora
  do bundle inicial). Preenchido → inicializa e registra o `ErrorHandler`.

## 5. Alertas (Prometheus + Alertmanager)

O Prometheus avalia as regras de `observability/prometheus/alerts.rules.yml` e dispara para o
**Alertmanager** (serviço no `docker-compose.observability.yml`, UI em `http://localhost:9093`).

**Regras (9, em 3 grupos)** — usam só métricas já existentes (sem mudança no backend):

| Alerta | Dispara quando | Severidade |
|--------|----------------|-----------|
| `BackendDown` | scrape do backend falha por 1min | critical |
| `HighErrorRate5xx` | 5xx > 5% das requisições (5min) | critical |
| `AuthUnauthorizedSpike` | 401/403 > 1/s (5min) — brute force/credential stuffing | warning |
| `RateLimitSpike` | 429 > 0,5/s (5min) — abuso | warning |
| `HighLatencyP95` | p95 > 1s (10min) | warning |
| `PaymentWebhookErrors` | erro 4xx/5xx no `/api/billing/webhook*` (10min) | warning |
| `PasswordResetSpike` | `/api/auth/forgot-password` > 0,5/s (5min) — abuso do reset | warning |
| `JvmHeapHigh` | heap > 90% (10min) | warning |
| `DbPoolSaturation` | conexões HikariCP > 90% do pool (5min) | warning |

- **Ver disparos:** Prometheus `http://localhost:9090/alerts` (estado das regras) e Alertmanager
  `http://localhost:9093` (alertas agrupados/roteados).
- **Local:** o receiver `default` é *null* (não notifica) — os alertas ficam visíveis só nas UIs.
- **Produção:** descomente um canal em `observability/alertmanager/alertmanager.yml` — **e-mail via
  Brevo SMTP** (`smtp-relay.brevo.com:587`) ou **Slack** (webhook) — e preencha os segredos.
- **Testar uma regra:** baixe o threshold (ex.: `HighLatencyP95 > 0`) ou gere carga/erros no backend e
  observe o alerta passar de *inactive* → *pending* → *firing*.
- Thresholds são padrões conservadores de dev — ajuste por ambiente conforme o tráfego real.

### Healthcheck externo (black-box)

Além do `up` (scrape interno) e do `/actuator/health` (usado pelo Docker), há uma sonda **black-box**
que faz `GET` no HTTP do app "de fora do processo", via **Blackbox Exporter** (serviço no compose,
`:9115`). O Prometheus raspa o `/probe` do exporter (job `blackbox-http`) contra:

- `http://host.docker.internal:8080/actuator/health` (backend)
- `http://host.docker.internal:4200` (frontend)

Métricas: `probe_success`, `probe_duration_seconds`, `probe_ssl_earliest_cert_expiry`. Alertas (grupo
`platform-blackbox`):

| Alerta | Dispara quando | Severidade |
|--------|----------------|-----------|
| `EndpointDown` | `probe_success == 0` por 1min (app/rede/borda fora) | critical |
| `ProbeSlow` | resposta HTTP da sonda > 2s por 5min | warning |
| `SslCertExpiringSoon` | certificado TLS expira em < 14 dias (só alvos https) | warning |

> **Em produção**, troque os `targets` do job `blackbox-http` (em `prometheus.yml`) pelas **URLs
> públicas** (`https://app.DOMINIO/...`) — aí o `SslCertExpiringSoon` passa a valer.

**Monitor verdadeiramente externo (pós-deploy):** o Blackbox roda junto do app — se o host inteiro cair,
a sonda cai junto. Para pegar falha de host/borda/DNS, use um monitor **fora da infra** pingando a URL
pública. Recomendado: **Cloudflare Health Checks** (probes da rede global da Cloudflare, já que o app
fica atrás dela) apontando para `https://app.DOMINIO/actuator/health`, com notificação por e-mail.
Alternativas: UptimeRobot, BetterStack, Grafana Cloud Synthetic. Requer a URL pública → **fica para o deploy**.

## 6. Hardening de produção (pendências da borda)

- **`/actuator/prometheus` é público** para o scrape local funcionar. Em produção, **não** exponha esse
  endpoint pela internet:
  - Opção A (recomendada): bloqueie `/actuator/**` (exceto `/actuator/health`) na borda **Cloudflare**
    e deixe o Prometheus raspar o container pela rede interna da VPS.
  - Opção B: mova o actuator para uma **porta de management** separada (`management.server.port`) não
    roteada pelo túnel. (Atenção: o healthcheck do `docker-compose.yml` e a skill `run` usam `:8080/actuator/health`.)
- Ajuste `SENTRY_TRACES_SAMPLE_RATE` por ambiente (custo de tracing).
- Retenção do Prometheus/Loki e persistência do Grafana ficam a cargo do host de produção.

## 7. Arquivos

| Arquivo | Papel |
|---------|-------|
| `docker-compose.observability.yml` | Stack local (Prometheus + Alertmanager + Loki + Grafana) |
| `docker-compose.observability.prod.yml` | Stack de produção na VPS (projeto `answer-obs`, ver §8) |
| `observability/prod/*` | Configs de produção (scrape interno, sondas nas URLs públicas, Loki com retenção, Alertmanager) |
| `observability/prometheus/prometheus.yml` | Scrape config + rule_files + alertmanager |
| `observability/prometheus/alerts.rules.yml` | Regras de alerta (disponibilidade, HTTP/segurança, black-box, recursos) |
| `observability/alertmanager/alertmanager.yml` | Roteamento/receivers dos alertas (null local; e-mail/Slack em prod) |
| `observability/blackbox/blackbox.yml` | Healthcheck externo (black-box): módulo http_2xx do Blackbox Exporter |
| `observability/loki/loki-config.yml` | Loki single-binary (filesystem) |
| `observability/grafana/provisioning/**` | Datasources + provider de dashboards |
| `observability/grafana/dashboards/backend-overview.json` | Dashboard inicial (req/status, erro, p95, JVM, logs) |
| `backend/.../modules/admin/observability/PrometheusQueryClient.java` | Consulta séries do Prometheus |
| `backend/.../modules/admin/observability/LokiQueryClient.java` | Consulta logs do Loki |
| `backend/.../resources/logback-spring.xml` | Appender Loki (loki4j), ativo só com `LOKI_URL` |
| `frontend/.../core/observability/sentry.ts` | Init lazy do Sentry (frontend) |

## 8. Produção (VPS) — no ar desde 2026-10-13

Stack em **projeto Compose separado** (`answer-obs`), entrando na rede `answer_edge` do compose principal.
Subir/derrubar a observabilidade **nunca** recria backend, banco ou túnel.

| Serviço | Papel | Limite RAM | Retenção |
|---------|-------|-----------|----------|
| Prometheus | raspa `backend:8080/actuator/prometheus` (rede interna) + avalia as 12 regras | 768 MB | 15 dias / 2 GB |
| Blackbox | sonda `https://api.sapiamente.com/actuator/health` e `https://sapiamente.com` (passa pela Cloudflare) | 64 MB | — |
| Loki | recebe os logs do backend (loki4j, label `application=platform-backend`) | 512 MB | 7 dias (compactor) |
| Alertmanager | **receiver nulo** — canal ainda não ligado (passo 2) | 128 MB | — |
| Grafana | painéis, só em `127.0.0.1:3001` da VPS | 256 MB | — |

- **Nada exposto à internet:** nenhuma rota do túnel aponta para esses serviços; o Grafana escuta só no
  localhost da VPS; `/actuator/prometheus` segue bloqueado na borda (403).
- **Backend:** `.env` da VPS com `PROMETHEUS_URL=http://prometheus:9090` e `LOKI_URL=http://loki:3100`
  (acende o gráfico de req/min e o stream de logs do Dashboard admin).
- **Abrir o Grafana:** `ssh -L 3001:127.0.0.1:3001 root@SEU_SERVIDOR` e acessar
  `http://localhost:3001` — usuário `admin`, senha em `GRAFANA_ADMIN_PASSWORD` no `/root/answer/.env`.
- **Atualizar configs:** o `deploy.yml` **não** sincroniza estes arquivos. Copie
  `docker-compose.observability.prod.yml` + `observability/` para `/root/answer` (scp) e rode
  `docker compose -p answer-obs -f docker-compose.observability.prod.yml up -d`.
- **Ligar alertas por e-mail (passo 2):** trocar `observability/prod/alertmanager.yml` pelo receiver de
  `observability/alertmanager/alertmanager.yml` (o `smtp_password` já existe na VPS) e recriar o alertmanager.
- **Gotcha loki4j 2.x:** labels vão em `<labels>` (um `chave=valor` por linha). O bloco `<format><label>`
  do 1.x é ignorado em silêncio — os logs chegam, mas com labels padrão (`app=default`) e a query do
  dashboard volta vazia.

## 9. Quem, quando e de onde — país e linha do tempo do usuário (2026-11-03)

**País (só o país, nunca o IP):** a Cloudflare manda o país de cada requisição no cabeçalho
`CF-IPCountry` (ISO alpha-2, ex.: `BR`). `ClientCountry` normaliza (`XX` = desconhecido e `T1` = Tor
viram vazio). Ele é gravado em dois lugares:

- **`analytics_events.country`** (migration V102): cada evento de uso (tela vista, planos, paywall,
  `app_open`) passa a ter o país. Continua valendo só para quem aceitou os cookies de medição.
- **Logs (Loki):** o `RequestLogContextFilter` põe no MDC o usuário autenticado (e-mail do token) e o
  país; o appender Loki acrescenta ao fim de cada linha `| user=<email> country=<CC>` (`-` quando não
  há usuário ou país). Linhas de jobs agendados e da cadeia de segurança (ex.: `jwt_auth_failed`)
  saem com `user=- country=-`.

**Painel "Sapiamente — Linha do tempo do usuário"** (`observability/grafana/dashboards/user-timeline.json`,
uid `answer-user-timeline`): digite o e-mail no campo do topo e veja o total de linhas, os países de
acesso, a atividade ao longo do tempo e o log completo do que a pessoa fez. Embaixo, dois painéis
gerais: requisições por país e os usuários mais ativos no período. Os logs ficam **7 dias** no Loki.

Consultas úteis no Explore:

```logql
{application="platform-backend"} |= "| user=ana@exemplo.com country="
sum by (country) (count_over_time({application="platform-backend"} | regexp "\| user=\S+ country=(?P<country>[A-Z]{2})" [24h]))
```

**Publicar o painel na VPS** (o deploy não sincroniza estes arquivos): `scp` do JSON para
`/root/answer/observability/grafana/dashboards/` — o provisionamento do Grafana recarrega sozinho.

**LGPD:** o país é dado pessoal derivado do IP; a política de privacidade deve citar "país aproximado
de acesso" entre os dados técnicos coletados.
