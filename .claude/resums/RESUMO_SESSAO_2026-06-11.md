# Resumo da Sessão — 2026-06-11 (inclui 2026-06-10)

## 2026-06-10 — Hardening de Segurança (branch `security/hardening-fase-1-4`)

Varredura + hardening em 4 fases sobre o código das Fases 1–4:

- **Endpoint de imagens do Drive** com whitelist (anti-SSRF/proxy aberto)
- **Webhook de billing** protegido por segredo compartilhado + ownership no cancelamento de assinatura
- **Correção de XSS** no `FormatTextPipe`
- **Rate limiting ampliado** (`RateLimitFilter`: chave por usuário autenticado, headers `X-Forwarded-For` forjados ignorados, `CF-Connecting-IP` aceito só de proxy confiável)
- **Erro 500 genérico em prod** (sem stack trace/detalhes internos) — `GlobalExceptionHandler`
- **Swagger desativado em prod**
- **Tokens de auth migrados para Postgres** (migration V16 — confirmação de e-mail, reset de senha, troca de e-mail; hash SHA-256, uso único, expiração)
- **Refresh tokens com rotação e revogação** (migration V17 — detecção de reuso por família)
- **Complexidade de senha** no cadastro/reset
- **Claims `iss`/`aud` no JWT** (`JwtService`)
- `backend/service-account.json` removido do rastreamento + `.gitignore`

> ⚠️ **AÇÃO PENDENTE (externa):** a chave do service account `answer-img@simulados-plataform.iam.gserviceaccount.com` foi commitada em `151ccba` e segue no histórico do git — **revogar e rotacionar no Google Cloud Console**. Até lá, considerar comprometida.

> Nota de deploy: JWTs antigos ficam inválidos (exigem `iss`/`aud`) e refresh tokens antigos não existem na tabela — usuários precisam relogar uma vez.

Commit que consolidou esse trabalho: `0cf4510 Alteracoes gerais v0.4.0`.

---

## 2026-06-11 — Fase 6 concluída (dados reais)

**Backend:**
- `DashboardResponse.UserInfo`: `coins`, `lives`, `livesMax` (de `RoletaConfig`), `xpToNextLevel`, `levelThreshold`; `UserProfileResponse` com os mesmos campos
- `XpService`: helpers estáticos `xpToNextLevel()`/`levelThreshold()` — fonte única da curva de níveis (máx. **6 — Lendário, 12.000 XP**)
- `PlanResolverService` (shared/plan): plano vigente via assinatura ativa em `subscriptions` (com expiração) — substituiu `"free"` hardcoded em `AuthService`, `GoogleAuthService`, `ProfileService`, `DashboardService`
- `Summary.averageTimePerQuestionSeconds` real (nova query `findAvgTimePerQuestionByUserId`)

**Frontend:**
- Topbar sem `LEVEL_THRESHOLDS` duplicado; `core/utils/level.util.ts` como **fallback da curva** quando o backend não envia os campos (corrigiu barra de XP zerada / falso "nível máximo")

---

## 2026-06-11 — Suíte de testes completa + auditoria

- **Backend: 46 → 218 testes** (Mockito/AssertJ) — auth, Google OAuth, stores de token, profile, exams com ownership 403, scoring ENEM, roleta, billing/planos, rate limit, gamificação, avatar, preferências
- **Frontend: 6 → 137 testes** (vitest) — services HTTP, guard, interceptor JWT (401→refresh→retry), lógica de dashboard/perfil/topbar, lottie-icon; `app.spec.ts` quebrado corrigido
- Relatório completo + **12 achados de produção**: `docs/tests/RELATORIO_TESTES_2026-06-11.md`

### Achados de segurança corrigidos (1–3)
1. **`confirmEmailChange` revalida disponibilidade do e-mail** — conflito → 409 + token consumido (antes: 500 por unique constraint)
2. **`resetPassword` revoga todos os refresh tokens do usuário** (`revokeAllByUserId`) — sessões de possível invasor morrem ao trocar a senha
3. **Webhook de billing funcional** (sem gateway externo — Asaas pendente): `SUBSCRIPTION_CREATED`/`PAYMENT_CONFIRMED` → ACTIVE (idempotente), `PAYMENT_FAILED` → PAST_DUE, `SUBSCRIPTION_CANCELLED` → CANCELLED; migration **V18** (defensiva: o banco Neon adotado via baseline não tem o enum da V3)

### Correções no frontend derivadas da auditoria
- `PerfilComponent.isPremium` não retorna mais `true` com perfil `null` (flash premium no loading)

---

## 2026-06-11 — Lottie + ajustes visuais

- **lottie-web** (player light em chunk lazy) + componente `app-lottie-icon` (src/size/loop/playing/grayscale)
- **11 animações autorais** em `assets/lottie/`: `coin` (moeda girando), `flame` (chama bezier + brasa incandescente), `star`, `medal-ring` (anel pulsante p/ emoji), `trophy`/`trophy-silver`/`trophy-bronze` (**taça** com alças/haste/base), `ring` (anel do avatar), `bolt` (raio XP), `target` (alvo), `doc` (folha com **riscos que se escrevem em sequência**)
- Correção estrutural: **ordem de empilhamento Lottie** (primeira forma renderiza por cima) — consertou moeda/alvo/brasa/folha que apareciam como círculos/folha em branco
- **Topbar**: moeda Lottie + **barra de XP e contadores animados em tempo real** (rAF count-up quando o perfil muda; roleta/simulado já recarregam o perfil ao ganhar XP); **menu centralizado**
- **Dashboard/Trilha**: decorações de moeda removidas; trilha dinâmica — nó atual pulsa, segmento até ele com animação de fluxo, faíscas seguem o nó atual; conquistas com `medal-ring`; ofensiva com chamas
- **Simulados concluídos**: card **branco** + troféu animado por faixa (≥70 ouro, 40–69 prata, <40 bronze)
- **Resumo da roleta** (parcial e final): todos os ícones animados

---

## 2026-06-11 — Perfil completo

**Redesign conforme `.claude/Handoff-Perfil-Evolucao.md`:**
- Hero sempre visível (avatar com anel Lottie, selo "Nível X · Tier", barra "Rumo ao próximo nível" real) + pílulas de abas
- Visão geral: 4 estatísticas, **Medalhas e Conquistas compactas com scroll interno** (máx. 200px)
- **Evolução**: gráfico de desempenho (ApexCharts + períodos) mantido intacto
- "Assinar Premium →" movido para o hero, ao lado do badge do plano

**Nova aba "Dados e configurações":**
- **Foto de perfil**: upload (JPG/PNG/WebP, máx 1MB, validação por **magic bytes** no servidor), salva em BYTEA (`user_avatars`), exibida no card/hero/topbar; galeria de avatares template (rasterização p/ WebP no cliente)
- **Dados do Perfil**: nome editável + salvar; e-mail pelo fluxo seguro (senha + link)
- **Segurança**: UI de troca de senha (endpoint já existia)
- **Estatísticas resumidas**: simulados, média de acertos, melhor disciplina, horas de estudo (`totalStudySeconds`), **recorde de streak** (`user_progress.longest_streak`, mantido pelo `XpService`), ofensiva atual
- **Configurações e Parametrizações**: toggles de notificação (simulados/streak/conquistas), **modo escuro**, nº de questões por simulado (5–180), dificuldade padrão, disciplinas por foco (chips das trilhas) — persistidos em `user_preferences` (`GET/PUT /api/users/me/preferences`)
- Migration **V19**: `user_avatars` + `user_preferences` + `longest_streak`

**Modo escuro:**
- `ThemeService` (classe `dark` no body + localStorage) + tokens `body.dark` em `styles.scss`
- Fixes: toggle **salva no banco imediatamente** (auto-save) e o tema ativo vence sobre resposta defasada do servidor; **aliases de CSS variables redeclarados** no escopo escuro (alias computado no `:root` não reage ao override dos tokens-base) — corrigiu a ilegibilidade da tela de Planos

---

## Infra / processo

- Migration V18 reescrita defensivamente após falha real no Neon (tipo enum inexistente — schema adotado via baseline)
- `angular.json`: `allowedCommonJsDependencies` para o lottie light
- `application.yml`: limite multipart 2MB
- Ambiente sobe pela skill `/run` (1 janela PowerShell por stack)

## Estado dos testes ao final

| Suíte | Total |
|---|---|
| Backend (`mvn test`) | **218** ✅ |
| Frontend (`ng test` / vitest) | **137** ✅ |

## Pendências conhecidas

1. 🔴 **Rotacionar a chave do Google service account** (exposta no histórico git — ação externa do usuário)
2. Integração real Asaas (`AsaasPaymentProvider`) — webhook interno já pronto
3. Achados de auditoria ainda abertos: PII inconsistente em logs, múltiplas tentativas IN_PROGRESS no `startAttempt`, `consecutivosAtAnswer` zerado no level-up da roleta, `updateStreak` dependente de dirty-checking, `parseUserFromToken` hardcoda plan FREE (flash de anúncio pós-F5), interceptor JWT sem fila de refresh
4. Testes de controller (MockMvc) e integração com Postgres real (Testcontainers); `data-cy` nos templates para E2E
5. Parametrizações (`questionsPerExam`, `defaultDifficulty`, `focusSubjects`) persistidas — aplicar na geração de simulados na Fase 7; toggles de notificação aguardam o sistema de notificações
