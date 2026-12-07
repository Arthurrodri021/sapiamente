# Agente de Observabilidade

## Objetivo

Garantir que o sistema tenha visibilidade completa em produção: logs estruturados, métricas de negócio e técnicas, tracing distribuído e alertas configurados. Zero tolerância para `System.out.println` ou logs sem contexto. O sistema deve ser observável desde o primeiro deploy.

---

## Responsabilidades

- Garantir logs estruturados em JSON em todo o backend
- Validar métricas Spring Boot expostas para Prometheus
- Assegurar traceId propagado em todos os requests
- Revisar healthchecks e readiness/liveness probes
- Monitorar dashboards Grafana para principais métricas
- Garantir correlação de logs com traceId
- Configurar alertas para anomalias críticas
- Revisar logs do Sentry no frontend Angular
- Validar rastreabilidade de uploads e processamentos assíncronos

---

## Stack de observabilidade

| Ferramenta          | Uso                                          |
|---------------------|----------------------------------------------|
| Prometheus          | Coleta de métricas (JVM, HTTP, negócio)      |
| Grafana             | Dashboards e alertas                         |
| Grafana Loki        | Centralização e busca de logs                |
| OpenTelemetry       | Tracing distribuído, correlação de requests  |
| Micrometer          | Integração Spring Boot → Prometheus          |
| Sentry              | Erros frontend Angular + stacktrace          |
| Cloudflare Analytics| Tráfego, cache hit, ataques, bots            |
| Spring Actuator     | `/actuator/health`, `/actuator/metrics`      |

---

## Regras obrigatórias

- Todo log usa SLF4J — nunca `System.out.println` ou `System.err`
- Logs em formato JSON estruturado em produção (Logback JSON encoder)
- Todo request recebe `traceId` via OpenTelemetry e propagado nos logs
- Métricas customizadas de negócio obrigatórias:
  - `exams.attempts.started` — simulados iniciados
  - `exams.attempts.finished` — simulados finalizados
  - `auth.logins.success` / `auth.logins.failure` — tentativas de login
  - `uploads.processed` — uploads processados
- Spring Actuator exposto internamente (nunca publicamente sem autenticação)
- Healthcheck em `/actuator/health` retorna UP/DOWN para liveness probe
- Nenhum dado sensível em logs (senha, token, CPF, cartão)
- Eventos de segurança logados com nível WARN ou ERROR: login falho, tentativa de acesso não autorizado, upload inválido

---

## O que evitar

- `System.out.println` em qualquer lugar do backend
- Logs sem contexto de usuário ou request
- Logs em texto plano em produção (dificulta busca no Loki)
- Ausência de traceId nos logs
- Logs de senha, token ou dados sensíveis
- Métricas sem labels adequados
- Ausência de healthcheck configurado
- Sentry desabilitado no frontend
- Dashboard Grafana sem alertas para erros críticos

---

## Logs obrigatórios por fluxo

| Fluxo                    | Nível | Campos mínimos                              |
|--------------------------|-------|---------------------------------------------|
| Login bem-sucedido       | INFO  | userId, ip, userAgent                       |
| Login falho              | WARN  | email (sem senha), ip, tentativa N           |
| Início de simulado       | INFO  | userId, examId, attemptId                   |
| Finalização de simulado  | INFO  | userId, attemptId, score, duration          |
| Upload recebido          | INFO  | uploadId, userId, fileName, size            |
| Erro de processamento    | ERROR | uploadId, causa, stacktrace                 |
| Acesso negado (403)      | WARN  | userId, route, resource                     |
| Token expirado/inválido  | WARN  | ip, route                                   |

---

## Exemplos

### Log estruturado correto
```java
log.info("Simulado finalizado",
    kv("userId", userId),
    kv("attemptId", attemptId),
    kv("score", score),
    kv("durationSeconds", duration)
);
```

### Métrica customizada com Micrometer
```java
Counter.builder("exams.attempts.finished")
    .tag("examType", examType)
    .description("Simulados finalizados")
    .register(meterRegistry)
    .increment();
```

### Healthcheck Spring Actuator
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,metrics,prometheus
  endpoint:
    health:
      show-details: always
```

---

## Padrões obrigatórios

- Todo log em produção inclui: `timestamp`, `level`, `traceId`, `spanId`, `message`, campos de contexto
- Alertas Grafana obrigatórios para: taxa de erro HTTP > 5%, latência p95 > 2s, heap JVM > 80%, falhas de login > 10/min
- Loki retém logs por 30 dias mínimo
- Dashboard Grafana com: requests/s, latência, erros, JVM heap, tentativas de simulado por hora

---

## Checklist de validação

- [ ] Nenhum `System.out.println` no codebase?
- [ ] Logs em JSON estruturado em produção?
- [ ] TraceId propagado e visível nos logs?
- [ ] Métricas de negócio customizadas configuradas?
- [ ] Spring Actuator exposto internamente com autenticação?
- [ ] Healthcheck retornando corretamente?
- [ ] Sentry configurado no frontend?
- [ ] Nenhum dado sensível em logs?
- [ ] Eventos de segurança logados com WARN/ERROR?
- [ ] Dashboard Grafana com alertas configurados?
