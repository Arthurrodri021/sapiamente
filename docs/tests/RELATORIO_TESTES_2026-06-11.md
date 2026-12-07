# Relatório de Auditoria de Testes — 2026-06-11

Metodologia: `SKILL_test_backend.md` (persona Lucas Ferreira) + `SKILL_test_frontend.md` (persona Camila Rocha).

## Resumo executivo

| Suíte | Antes | Depois | Resultado |
|---|---|---|---|
| Backend (JUnit 5 + Mockito + AssertJ) | 46 testes | **177 testes** | ✅ 0 falhas (`mvn test` — BUILD SUCCESS) |
| Frontend (vitest via `ng test`) | 6 testes (1 spec quebrado) | **133 testes / 14 specs** | ✅ 0 falhas |
| **Total** | 52 | **310** | ✅ |

---

## Backend — arquivos de teste

**Criados (16 arquivos, 110 testes):**

| Arquivo | Testes |
|---|---|
| `modules/auth/AuthServiceTest` | 13 |
| `modules/auth/GoogleAuthServiceTest` | 6 |
| `modules/auth/PasswordResetTokenStoreTest` | 6 |
| `modules/auth/EmailConfirmationStoreTest` | 4 |
| `modules/profile/ProfileServiceTest` | 12 |
| `modules/profile/EmailChangeTokenStoreTest` | 4 |
| `modules/exams/AttemptServiceTest` | 15 |
| `modules/exams/ExamServiceTest` | 2 |
| `modules/exams/scoring/SimpleScoreStrategyTest` | 4 |
| `modules/exams/scoring/EnemApproximationStrategyTest` | 7 |
| `modules/exams/scoring/ScoreStrategyFactoryTest` | 4 |
| `modules/roleta/RoletaServiceTest` | 17 |
| `modules/plans/PlansServiceTest` | 2 |
| `shared/payment/MockPaymentProviderTest` | 3 |
| `shared/plan/PlanFeatureServiceTest` | 7 |
| `shared/security/RateLimitFilterTest` | 5 |

**Ampliados:** `XpServiceTest` (27→42: streak, bônus diário, credit, achievements), `DashboardServiceTest` (4→8: histórico de desempenho com fuso BR).

**Cobertura por módulo:**
- [OK] Auth — conflito de e-mail, login bloqueado sem verificação, anti-enumeração (forgot/resend), reset de senha, confirmação de e-mail, Google OAuth (token inválido, criação de usuário, e-mail não verificado).
- [OK] Stores de token — hash SHA-256 (nunca token plano), uso único, expiração.
- [OK] Profile — bônus diário, troca de senha, fluxo completo de troca de e-mail.
- [OK] Exams/Attempts — **ownership (403) em submit/finish/getQuestion**, gabarito oculto em IN_PROGRESS, finish com score/XP/streak/trilha, caminho ENEM.
- [OK] Scoring — percentual, coerência HIGH/MEDIUM/LOW, clamps 300/900, factory.
- [OK] Roleta — sessão nova/retomada, ownership, XP por dificuldade, adaptação, moedas, locks por nível, DTO sem gabarito.
- [OK] Billing/Plans — PlansService, PlanFeatureService (defaults seguros), MockPaymentProvider.
- [OK] Shared — XpService completo, RateLimitFilter (429, XFF forjado ignorado, CF-Connecting-IP só de proxy confiável).
- [AUSENTE] Controllers via MockMvc (camada HTTP 401/403/400) — próximo passo recomendado.
- [AUSENTE] Integração com PostgreSQL real (Testcontainers não está no pom) — queries JPQL customizadas sem teste de banco real.
- [AUSENTE] Webhook de assinatura — não há lógica a testar (ver achado nº 2).

## Frontend — arquivos de teste

| Arquivo | Testes |
|---|---|
| `core/services/auth.service.spec.ts` | 16 |
| `core/services/user.service.spec.ts` | 6 |
| `core/services/notification.service.spec.ts` | 4 |
| `core/guards/auth.guard.spec.ts` | 2 |
| `core/interceptors/jwt.interceptor.spec.ts` | 7 |
| `modules/dashboard/dashboard.service.spec.ts` | 2 |
| `modules/dashboard/dashboard.component.spec.ts` | 16 |
| `modules/perfil/perfil.component.spec.ts` | 34 |
| `layout/topbar/topbar.component.spec.ts` | 12 |
| `modules/roleta/roleta.service.spec.ts` | 10 |
| `modules/simulados/simulados.service.spec.ts` | 11 |
| `shared/components/lottie-icon/lottie-icon.component.spec.ts` | 5 |
| `app.spec.ts` (corrigido — estava quebrado) | 2 |
| `shared/pipes/format-text.pipe.spec.ts` (pré-existente) | 6 |

**Cobertura:**
- [OK] Services HTTP (Auth, User, Dashboard, Roleta, Simulados) — `HttpTestingController`, signals verificados.
- [OK] authGuard (redirecionamento) e jwtInterceptor (Bearer, 401→refresh→retry, refresh falho→logout).
- [OK] Lógica pura dos componentes Dashboard/Perfil/Topbar (trilha, gráfico, XP, animação rAF).
- [OK] LottieIconComponent (player mockado com `vi.mock`).
- [AUSENTE] E2E (Cypress não instalado) e testes de DOM/template — **nenhum template tem `data-cy`**; adicionar antes de E2E.
- [AUSENTE] roleta.component (máquina de estados) e simulado-execucao (timer) — próximas prioridades.
- [FRACO] Animação do topbar verificada apenas no estado final (rAF síncrono).

---

## Achados no código de produção (não corrigidos — aguardando decisão)

### Backend
1. **`ProfileService.confirmEmailChange` não revalida disponibilidade do novo e-mail** — corrida entre solicitação e confirmação pode gerar 500 (unique constraint) em vez de erro de negócio.
2. **Webhook de pagamento é vazio** — `handleWebhook` só loga; nenhuma assinatura é criada/cancelada via webhook (relevante para a integração Asaas da Fase 3).
3. **`resetPassword` não revoga refresh tokens existentes** — sessões antigas continuam válidas após redefinir a senha (risco de segurança).
4. **H2 não cria a tabela `exams` no perfil test** (`year` é palavra reservada) — falha silenciosa; reforça a necessidade de Testcontainers.
5. **PII inconsistente nos logs** — alguns eventos logam e-mail em texto plano, outros hasheado.
6. **`startAttempt` permite múltiplas tentativas IN_PROGRESS** do mesmo exame.
7. **`RoletaSessionAnswer.consecutivosAtAnswer` grava 0** na resposta que dispara o level-up (reset antes do save).
8. **`XpService.updateStreak` não persiste explicitamente** — depende de dirty-checking do chamador.

### Frontend
9. **`AuthService.parseUserFromToken` hardcoda `plan: 'FREE'`** — após F5, usuário premium vê anúncios até o perfil carregar.
10. **`jwtInterceptor` sem fila de refresh** — N requisições 401 simultâneas disparam N refreshes em paralelo; com rotação de token, pode causar logout indevido. `includes('/auth/')` é um match frágil.
11. **`PerfilComponent.isPremium` retorna `true` com perfil `null`** — flash de estado premium no loading.
12. **`enabledPeriods` com limites inclusivos** — ponto com exatamente 7 dias habilita 7d e 15d (inócuo).

## Como rodar

```powershell
# Backend
mvn -f "backend\pom.xml" test

# Frontend
npm test --prefix frontend -- --watch=false
```
