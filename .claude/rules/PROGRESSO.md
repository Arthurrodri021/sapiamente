# Progresso do Projeto — Rastreamento por Fase

## Regra de Trabalho (definida em 2026-06-08)

> **Redesign + Funcionalidade juntos:** a cada fase de desenvolvimento concluída, o redesign visual (conforme `handoff/Handoff-Answer-Frontend.md`) é aplicado à(s) tela(s) correspondente(s) antes de considerar a fase pronta. Nenhuma fase é entregue sem o visual aprovado do Handoff.

---

## Estado Atual das Fases

### ✅ Fase 0 — Organização
- Estrutura de projeto criada (Angular + Spring Boot)
- Documentação base: ROADMAP, contratos de API, decisões de produto, design system
- Backlog inicial definido

---

### ✅ Fase 1 — Fundação Técnica

**Backend:**
- Java 21 + Spring Boot 3 com arquitetura modular
- Spring Security + JWT + Google OAuth
- Swagger/OpenAPI disponível em `/swagger-ui.html`
- Validações com Bean Validation
- Tratamento global de exceções
- Java Records para requests/responses
- CORS configurado
- Headers de segurança
- Rate limiting básico (Bucket4j)
- Logs estruturados (Logstash)
- Profiles `dev`, `test`, `prod`
- Conexão com PostgreSQL (Neon) via Flyway + HikariCP

**Frontend:**
- Angular 17 standalone components + Signals + RxJS
- Rotas com lazy loading + guards + interceptors
- Layout base: **Topbar fixa** (redesign aplicado conforme Handoff)
- Design system: tokens CSS, Roboto, TailwindCSS + Angular Material
- `styles/_answer-theme.scss` criado com classes globais do Handoff
- Background gradient do app aplicado

**Redesign Handoff aplicado:**
- ✅ Topbar (`.topbar`, `.logo`, `.user-cluster`, `.u-stat`, etc.)

---

### ✅ Fase 2 — Autenticação Completa

**Backend:**
- Cadastro, login, logout
- Refresh token (rotação)
- Recuperação de senha (token hash com expiração)
- Reset de senha
- Confirmação de e-mail
- Reenvio de confirmação
- Alteração de e-mail com confirmação
- Proteção contra enumeração de e-mails
- Rate limiting nos fluxos de auth
- Roles: STUDENT, ADMIN (estrutura no banco)
- Tokens armazenados com hash, uso único

**Frontend:**
- Telas: login, cadastro, forgot-password, reset-password, confirm-email, confirm-email-change
- Guards de rota (auth.guard)
- Interceptor JWT com refresh automático

**Redesign Handoff:** telas de auth usam visual próprio (login com sapo mascote). Não cobertas pelo Handoff de dashboard — manter como estão.

---

### ⚠️ Fase 2.1 — Segurança Generosa (parcialmente feita junto com Fase 2)

**Feito:**
- Rate limiting por IP nos endpoints de auth
- Validação de entrada (Bean Validation)
- Queries parametrizadas via JPA
- CORS restrito
- Headers de segurança básicos
- Tokens seguros (hash, expiração, uso único)
- Tratamento de erros sem vazamento de stack trace

**Feito no hardening pré-deploy (v0.38.0, 2026-07-13, branch `feature/seguranca-pre-deploy`):**
- ✅ Ownership (Fase 4) · ✅ CSP/HSTS/frame-ancestors (+ **object-src/base-uri/form-action** e novo **Permissions-Policy**)
- ✅ **Teto de corpo JSON** não-multipart (`RequestSizeLimitFilter`, 413, default 2 MB configurável)
- ✅ **Rate limit** estendido: `billing/coins/checkout`, `questions/*/report`, upload `admin/provas` (+`/images`)
- ✅ **Auditoria** com IP no login (sucesso/falha/bloqueios) via `ClientIp` — troca de senha/e-mail e suspensão já eram auditadas
- ✅ **Cap de segurança** nas listagens admin que crescem (provas, exams, cupons)

**Pendente (depende do deploy / borda):**
- Cloudflare WAF + Turnstile (cadastro/login/reset) — Fase 9/deploy
- Rate limiting por rota **na borda** + HSTS efetivo (só sobre HTTPS) + URL fixa do webhook Asaas — deploy
- Auditoria estruturada centralizada (`SecurityAuditService`) — refino futuro; hoje é ad-hoc por módulo
- Paginação completa das listagens admin (hoje: cap de resposta) — evolução futura

---

### ✅ Fase 3 — Monetização (estrutura completa, integração de gateway pendente)

**Feito:**
- Entidades no banco: `plans`, `subscriptions`
- `PlansController` + `PlansService` + `BillingController` (checkout)
- `BillingService` com abstração `PaymentProvider` (interface pronta para Asaas/MP/Stripe)
- Webhook de pagamento estruturado (`POST /api/billing/webhook`)
- Status de assinatura (`GET /api/billing/subscription`)
- Tela de Planos no Angular (cards, destaque, checkout)
- Controle de feature por plano (`PlanFeatureService`) — slot de anúncio condicional
- `PlansService`: plano free + premium-monthly + premium-annual

**Integração Asaas — SANDBOX (2026-06-11):**
- `AsaasPaymentProvider` (@Primary quando `ASAAS_API_KEY` presente; sem chave, volta ao Mock automaticamente — perfil test sempre Mock)
- Checkout via **payment links recorrentes** (`POST /paymentLinks`, chargeType RECURRENT, cycle MONTHLY/YEARLY, `externalReference = userUuid|planId`, callback de retorno para `/planos?checkout=success`) — não exige CPF no app
- `AsaasApi` (RestClient, header `access_token`, erros logados sem body sensível), `AsaasConfig` (`platform.asaas.*`: ASAAS_API_KEY/ASAAS_BASE_URL/ASAAS_SUCCESS_URL)
- `POST /api/billing/webhook/asaas` (público + token `asaas-access-token` = `BILLING_WEBHOOK_SECRET`, verificação timing-safe compartilhada via `WebhookSignatureVerifier`); `AsaasWebhookTranslator` mapeia eventos nativos → ciclo de vida interno (CONFIRMED/RECEIVED→ativa, OVERDUE→PAST_DUE, REFUNDED/CHARGEBACK/SUBSCRIPTION_DELETED→cancela; desconhecidos → 200 ignorado; fallback de externalReference via GET /paymentLinks)
- `BillingService.getSubscriptionStatus` agora lê da tabela `subscriptions` (fonte de verdade pós-webhook); cancel repassa `providerSubscriptionId` ao gateway (falha remota não bloqueia o cancelamento local)
- Frontend Planos: painel da assinatura atual (status Ativa/Pagamento pendente, próxima renovação, **cancelamento com confirmação**), retorno do checkout com polling de ativação (4s × 8) + recarga do perfil global
- Testes: +31 backend (provider, tradutor de webhook, verificador de assinatura, status) — suíte em 249

**Pendente:**
- Chaves de PRODUÇÃO do Asaas + URL fixa do webhook (deploy — Fase 10); em local, webhook exige túnel público
- Tela de Planos: redesign ViewLoja do Handoff (arquivo de handoff não está mais no repositório — visual atual mantido nos tokens do tema)

---

### ✅ Fase 4 — MVP de Simulados

**Backend:**
- `ExamController` + `AttemptController` com todos os endpoints
- `AttemptService`, `QuestionService` — iniciar, responder, finalizar
- Autorização por objeto (ownership de tentativas)
- Correção simples por percentual no `finishAttempt`
- Streak atualizado ao finalizar simulado
- Trilha de progresso avança ao finalizar simulado (`advanceTrail`)

**Frontend:**
- Tela de listagem de Simulados (`ViewSimulados`)
- Tela de Simulado em andamento (`simulado-execucao`)
- Timer, grade de questões clicável, revisão pós-prova

**Dashboard (melhorias junto com Fase 4):**
- `subject` populado em todas as questões (migration V13)
- `strongSubject` calculado por taxa de acerto real
- Conquistas vindas do banco (não mais mockadas)
- Trilha de progresso real com progressão ao finalizar simulado
- Streak funcional (`lastStudyDate` + `streakDays`)

---

### ✅ Fase Extra — Roleta de Questões

**Backend:**
- Migração V14: tabelas `roleta_sessions` + `roleta_session_answers`
- `RoletaConfig` como `@ConfigurationProperties` (feature flags: `livesGate`, `maxLives`, `adFreq`, `adaptTrigger`, `regenSec`)
- Entidades: `RoletaSession`, `RoletaSessionAnswer`
- Repositórios: `RoletaSessionRepository`, `RoletaSessionAnswerRepository`
- DTOs Java Records: `TrilhaItem`, `TrilhaQuestionsResponse`, `StartSessionResponse`, `SubmitRoletaAnswerResponse`, `FinishRoletaSessionResponse`, `RoletaConfigResponse`
- `RoletaService`: listagem de trilhas por subject, busca de questões sem gabarito, iniciar/retomar sessão, validar resposta + dificuldade adaptativa + XP + vidas, finalizar e abandonar sessão com crédito de XP/moedas
- `RoletaController`: 7 endpoints em `/api/roleta/**`
- `QuestionRepository`: métodos `findDistinctSubjects`, `countBySubject`, `findBySubjectWithOptions`

**Frontend:**
- `modules/roleta/roleta.model.ts` — interfaces TypeScript
- `modules/roleta/roleta.service.ts` — chamadas HTTP
- `modules/roleta/roleta.component.ts` — máquina de estados (`select → play → summary`) com Angular Signals
- `modules/roleta/roleta.component.html` — 3 telas: seleção de trilhas, partida, resumo
- `modules/roleta/roleta.component.scss`
- Rota `/roleta` adicionada em `app.routes.ts`
- Item "Roleta" adicionado ao `topbar.component.ts`
- CSS block "ROLETA DE QUESTÕES" adicionado a `_answer-theme.scss` (tokens `--wrong`, `--wrong-soft`, classes `.trilha-grid`, `.rl-hud`, `.diff-pill`, `.rl-opt`, `.sum-bar`, etc.)

**Mecânicas implementadas:**
- Dificuldade adaptativa: `adaptTrigger` acertos seguidos → sobe nível (toast visível)
- XP por dificuldade (10/20/30) + bônus de ofensiva
- Moedas = acertos × 4 (creditadas ao finalizar/abandonar)
- Feature flag `livesGate` (desligada por padrão; vidas nunca bloqueiam no MVP)
- Seleção de próxima questão no frontend (sem expor gabarito)
- Validação de acerto no servidor
- Sessão retomável: `GET /api/roleta/sessions/active?trilhaId=X`
- Anúncio intersticial a cada `adFreq` respostas (plano Grátis)
- Slot lateral `.ad-rail` (plano Grátis), sumido no plano Pago (`.no-ad`)
- Resumo parcial ao sair com ✕

---

### ✅ Fase 5 — Correção e Desempenho

**Backend:**
- `AttemptAnswerRepository`: query `findSubjectStatsByAttemptId` (acertos/total por matéria por tentativa)
- `AttemptAnswerRepository`: query `sumTimeSpentByAttemptId` (tempo total gasto respondendo)
- `AttemptAnswerRepository`: query `findDifficultyStatsByAttemptId` (acertos por dificuldade)
- `AttemptAnswerRepository`: query `findWeakSubjects` (piores disciplinas com mínimo de 3 respostas)
- `FinishAttemptResponse`: campos `subjectPerformance[]`, `avgTimePerQuestionSeconds`, `xpEarned`, `score.estimatedScoreMin/Max`, `score.coherence`, `score.difficultyBreakdown`
- `ScoreStrategy` pattern: `SimpleScoreStrategy`, `EnemApproximationStrategy`, `ScoreStrategyFactory`
- `AttemptService.finishAttempt`: calcula desempenho por matéria, tempo médio, XP e delega a estratégia de correção
- `DashboardService.getDashboard`: `weakSubjects` populado com as 3 disciplinas de pior desempenho (mín. 3 respostas)
- `DashboardService.getPerformanceHistory`: retorna tentativas agrupadas por dia (média por dia, fuso BR), sem limite de registros
- `ExamAttemptRepository`: método `findByUserIdAndStatusOrderByFinishedAtAsc` (sem limite)

**Frontend:**
- `simulados.model.ts`: interfaces `SubjectPerformance`, `DifficultyBreakdown`, `FinishAttemptResponse` estendida
- `simulado-execucao`: tela de resultado com barras por matéria (verde/amarelo/vermelho), tempo médio, badge de XP, bloco ENEM (faixa estimada, coerência, breakdown por dificuldade), aviso TRI
- Dashboard: "Pontos a melhorar" exibido como chips vermelhos no card Resumo de Desempenho
- Perfil (`/perfil`): aba "Desempenho" com gráfico de área (Evolução de Desempenho), seletor de período 7d/15d/30d/60d/90d com habilitação progressiva conforme histórico acumula, agrupamento por dia e tendência recalculada por período

---

### ✅ Fase 5.1 — Correção TRI real do ENEM (v0.19.0, 2026-06-19, branch `feature/regras-correcao`)

Implementa a correção por **Teoria de Resposta ao Item** (3PL, EAP) conforme `docs/TRI_REGRAS.md` + `docs/TRI_ANALISE_APROFUNDADA.txt`. Doc de funcionamento: `docs/CORRECAO_TRI.md`.

**Motor TRI puro (`modules/exams/scoring/tri`, sem deps externas):**
- `ThreeParamLogistic` (CCI 3PL), `QuadratureGrid` (40 nós [−4,4] + priori N(0,1) normalizada), `EapEstimator` (θ + PSD por EAP, estabilização log-sum-exp), `EnemScale` (`100·θ+500`), `TriItem`/`TriScore`/`TriScorer`, `ItemStatus` (CALIBRATED/NOT_CALIBRATED/ANNULLED). Provado por testes: coerência (mesmo nº de acertos → notas diferentes), θ finito em tudo-certo (EAP, não MLE), escala, filtragem de não-calibrados.

**COM CSV — parâmetros calibrados do INEP:**
- Migration **V42** `question_tri_params` (`a,b,c,d_scale,status,area,source`) + entity/repo.
- `MicrodadosTriParser` (CSV header-based, latin1) + `AdminTriService`/`AdminTriController`: `POST /api/admin/tri/import` (casa `CO_ITEM`↔`question_code`, classifica CALIBRATED/ANNULLED/NOT_CALIBRATED, valida `a>0`,`0≤c<1`) e `GET /api/admin/tri/summary`. Card "Correção TRI" na tela Inserir provas (só ENEM; Fonte derivada do nome do arquivo).

**Aba admin "JSON x TRI ENEM" (cruzamento automático):**
- `json-tri-matcher.ts`: agrupa o CSV por **`CO_PROVA`** e escolhe o caderno cujos **gabaritos** casam com o JSON (com `TP_LINGUA` Inglês/Espanhol e deslocamento Dia 1/Dia 2), trocando `questionCode`←`CO_ITEM`; mescla Dia 1+Dia 2. `TriHandoffService` leva o JSON processado + CSV para "Inserir provas". Botão **Processar** (relatório com caderno escolhido + placar de gabaritos) e **Abrir em Inserir provas** (redirect manual). CLI equivalente: `scripts/tri/gerar_co_item.mjs`.

**SEM CSV — Fase A (estimativa sintética):**
- `SyntheticTriParams`: deriva `(a,b,c)` da dificuldade (b: Fácil −1/Médio 0/Difícil +1; a=1; c=0,2; D=1) — só para provas ENEM. Preserva a coerência; **não** é nota oficial.
- `TriEnemScoringService.score(questions, correctIds, examType)`: hierarquia por item **calibrado (INEP) → sintético (ENEM) → fora (anulado/não-ENEM)**; nota por área com `source` = CALIBRATED/SYNTHETIC/MIXED; `lowPrecision` quando <5 itens; `applied=false` → fallback para a estimativa por dificuldade existente.
- `FinishAttemptResponse.triResult` (`applied`, `areas[]` com θ/PSD/itens/source). Tela de resultado: nota TRI por área + selo de procedência (calibrado/estimativa/misto), borda tracejada no sintético e aviso honesto.

**Planejado (não implementado):** Fase B — calibração interna (E-M Bock-Aitkin) a partir de `attempt_answers`; externalizar limiar/mapa sintético para `app_settings`.

**Testes:** backend **399 → 404** (motor, parser, scoring por área, import, sintético/coerência); frontend **196** (matcher JSON×CSV, services admin); build limpo.

---

### ✅ Fase 6 — Dashboard (concluída)

**Feito:**
- `DashboardController` + `DashboardService` + `GET /api/dashboard/me`
- Tela de Início redesenhada conforme `ViewInicio` do Handoff:
  - Banner "Simulado em Destaque" com `.card-bar` + `.banner`
  - Trilha de Progresso com SVG (nós absolutos + curvas bezier)
  - Resumo de Desempenho com `.stat-card` + `.stat-box`
  - Minhas Conquistas com `.badges` 4 colunas
  - Fórmula do Dia

**Dados reais (entregues em 2026-06-11):**
- `DashboardResponse.UserInfo`: `coins`, `lives`, `livesMax` (de `RoletaConfig.maxLives`), `xpToNextLevel`, `levelThreshold`
- `UserProfileResponse`: mesmos campos novos (`livesMax`, `xpToNextLevel`, `levelThreshold`)
- `XpService`: helpers estáticos `xpToNextLevel(totalXp)` e `levelThreshold(totalXp)` — única fonte de verdade da curva de níveis
- Topbar Angular: `LEVEL_THRESHOLDS` hardcoded removido; barra de XP usa `xpToNextLevel`/`levelThreshold` do backend
- `PlanResolverService` (shared/plan): plano vigente resolvido pela assinatura ativa mais recente na tabela `subscriptions` (com checagem de expiração); substituiu o `"free"` hardcoded em `AuthService`, `GoogleAuthService`, `ProfileService` e `DashboardService`
- `Summary.averageTimePerQuestionSeconds` real via `AttemptAnswerRepository.findAvgTimePerQuestionByUserId` (antes fixo em 0.0)
- `trackNodes[]` (campo `trail`) e `achievements[]` já vinham reais do banco desde a Fase 4
- Testes: `XpServiceTest` (28 casos), `PlanResolverServiceTest`, `DashboardServiceTest`

**Semântica dos campos de nível:**
- `xpToNextLevel` = XP que falta para o próximo nível (0 no nível máximo)
- `levelThreshold` = tamanho do degrau do nível atual em XP (0 no nível máximo)
- XP dentro do nível = `levelThreshold − xpToNextLevel`

---

### ✅ Fase Extra — Redesign Perfil + Lottie + Header (2026-06-11)

**Perfil (conforme `.claude/Handoff-Perfil-Evolucao.md`):**
- Hero sempre visível: avatar com anel Lottie + iniciais, nome, selo "Nível X · Tier", barra "Rumo ao próximo nível" com dados reais (`xpInLevel`/`levelThreshold`)
- Abas pílula "Visão geral | Evolução" (`.pills`/`.pill` em `_answer-theme.scss`)
- Visão geral: 4 cartões de estatística (`.pstat-grid`: XP com moeda Lottie, Acertos, Simulados, Ofensiva com chama Lottie), bento "Medalhas X/Y" (grade com Lottie `medal-ring` + emoji; bloqueadas em cinza), bento "Conquistas recentes" (troféu Lottie + XP), seção "Conta" com os formulários existentes (editar nome, alterar e-mail)
- Evolução: gráfico de desempenho (ApexCharts + seletor de período) mantido **exatamente como estava**
- Estatísticas/medalhas vêm do `GET /api/dashboard/me` (dados reais, sem mock)

**Lottie (lottie-web, player light em chunk lazy):**
- `shared/components/lottie-icon/lottie-icon.component.ts` — componente reutilizável (src, size, loop, playing, grayscale)
- Animações autorais em `assets/lottie/`: `coin` (moeda girando), `flame` (chama), `star` (faísca), `medal-ring` (anel de medalha pulsante), `trophy` (medalha completa), `ring` (anel do avatar)
- Topbar: moeda Lottie + **barra de XP e contadores animados em tempo real** (rAF count-up ao mudar o perfil — roleta/simulado já recarregam o perfil após ganhar XP)
- Dashboard: trilha (moeda/troféu/faíscas Lottie), conquistas com `medal-ring`, ofensiva com chamas Lottie

**Header:** itens de navegação centralizados (`.topbar-nav { justify-content: center }`)

**Correções de auditoria (2026-06-11, achados 1–3):**
- `confirmEmailChange` revalida disponibilidade do e-mail (409 + token consumido no conflito)
- `resetPassword` revoga todos os refresh tokens do usuário (`revokeAllByUserId`)
- Webhook de billing funcional e provider-agnóstico: `SUBSCRIPTION_CREATED`/`PAYMENT_CONFIRMED` → ACTIVE (idempotente), `PAYMENT_FAILED` → PAST_DUE, `SUBSCRIPTION_CANCELLED` → CANCELLED; migration V18 adiciona PAST_DUE ao enum; gateway real (Asaas) continua pendente — `MockPaymentProvider` mantém a abstração

**Ajustes visuais pós-feedback (2026-06-11):**
- Trilha: decorações de moeda/troféu removidas; faíscas seguem o nó atual; nó atual pulsa e o segmento até ele tem animação de fluxo (`seg-to-current`)
- `flame.json` refeita: chama dupla (bezier) + brasa incandescente na base
- Simulados concluídos: card branco com troféu Lottie por faixa de pontuação (≥70 ouro, 40–69 prata, <40 bronze — mesmas faixas das barras de resultado)
- Resumo da roleta (parcial e final): todos os ícones animados (troféu/estrela no herói, alvo, doc, raio, moeda, medalha da conquista dinâmica)
- Perfil: alvo e doc animados nas estatísticas; troféu no selo de nível máximo
- Novas animações: `bolt.json`, `target.json`, `doc.json`, `trophy-silver.json`, `trophy-bronze.json`
- Correção: `levelThreshold` ausente (resposta antiga) não exibe mais "Nível máximo alcançado" indevidamente — nível máximo real é 6 (Lendário, 12.000 XP)

**Extra da Fase 6 — Aba "Dados e configurações" no Perfil (2026-06-11):**

*Backend:*
- Migration V19: tabelas `user_avatars` (foto em BYTEA + content-type) e `user_preferences` (notificações, modo escuro, nº de questões, dificuldade padrão, disciplinas por foco), coluna `user_progress.longest_streak` (backfill = streak atual)
- Avatar: `POST /api/users/me/avatar` (multipart, validação por magic bytes JPEG/PNG/WebP, máx 1MB) + `GET /api/users/me/avatar` (bytes autenticados); `UserProfileResponse.hasAvatar`
- Preferências: `GET/PUT /api/users/me/preferences` — `{notifySimulados, notifyStreak, notifyAchievements, darkMode, questionsPerExam (5–180), defaultDifficulty (EASY|MEDIUM|HARD), focusSubjects[]}`; defaults sem linha no banco
- Estatísticas: `DashboardResponse.Summary.totalStudySeconds` (soma do tempo respondendo) e `UserInfo.longestStreak`; `XpService.updateStreak` mantém o recorde
- Troca de senha já existia (`PATCH /api/users/me/password`) — ganhou UI

*Frontend:*
- Perfil com 3 pílulas: **Visão geral | Dados e configurações | Evolução**
- Card do usuário: foto (ou iniciais) + "Editar foto" com upload validado no cliente (tipo/1MB); foto aparece também no hero do perfil e no avatar do topbar (blob autenticado via interceptor → object URL no `UserService.avatarUrl`)
- Card "Dados do Perfil": nome completo editável (salvar alterações), e-mail com o fluxo seguro de alteração (senha + link de verificação), status da assinatura (badge do plano + CTA premium)
- Card "Segurança": alteração de senha (senha atual + nova + confirmação, mín. 8)
- Quadro "Estatísticas resumidas": simulados concluídos, média de acertos, melhor disciplina, horas de estudo, recorde de streak, ofensiva atual — todos com ícones Lottie
- Card "Configurações e Parametrizações": 3 toggles de notificação (simulados/streak/conquistas), **modo escuro implementado** (ThemeService + tokens `body.dark` em styles.scss, persistido nas preferências e em localStorage), nº de questões por simulado, dificuldade padrão (pílulas Fácil/Médio/Difícil) e "Disciplinas por foco" (chips a partir das trilhas da roleta)
- Obs.: `questionsPerExam`, `defaultDifficulty` e `focusSubjects` ficam persistidos para a geração personalizada de simulados (Fase 7+); notificações ficam prontas para o sistema de notificações futuro

**Suíte de testes (2026-06-11):**
- Backend: 46 → **177 testes** (16 arquivos novos + 2 ampliados) — auth, profile, exams/ownership, scoring ENEM, roleta, billing, rate limit, gamificação. `mvn test` verde.
- Frontend: 6 → **133 testes** (12 specs novos, app.spec corrigido) — services HTTP, guard, interceptor JWT, lógica de dashboard/perfil/topbar, lottie-icon. `ng test` verde.
- Relatório completo + 12 achados de produção: `docs/tests/RELATORIO_TESTES_2026-06-11.md`

---

### ✅ Fase Extra — Redesign "Energetic Premium" (2026-06-12)

Aplicado conforme `docs/Answer-Design-System.md` + `docs/Handoff-Redesign-Completo.md` (os dois MDs são a especificação; o protótipo `answer-redesign.css`/`ad2-*.jsx` citado neles NÃO está no repositório — paletas dos temas alternativos derivadas da tabela §5).

**Fundação:**
- Novo sistema de tokens em `styles.scss` (`--paper/--surface/--ink/--teal/--lime/--coral/--gold/--violet/--stage-*/--r-*/--sh-*/--app-bg/--display`) + **ponte de compatibilidade** (tokens legados → novos) que migrou todas as telas de uma vez
- **4 temas** via `html[data-theme]` (Energetic/Royal Sunset/Coral Editorial/Aqua Pop) + switcher flutuante persistido; modo escuro recomposto sobre os novos tokens (componível com qualquer tema); **alto contraste** client-side no ThemeService (TODO backend)
- Fontes Space Grotesk (display) + Plus Jakarta Sans (texto); números gamificados em `--display`
- Lottie: assets novos `heart` e `confetti`; `prefers-reduced-motion` no componente (frame final estático)

**Telas:**
- **Header**: faixa full-bleed sticky com `--app-bg` espelhado, nav em pílula central (sem Planos — Loja via chip de moedas, Perfil via avatar), chips Lottie Vidas/XP/Moedas, avatar com anel
- **Início enxuto**: saudação + card escuro "Continuar trilha" + trilha (escala como unidade); removidos stats/conquistas/fórmula/banner (vivem no Perfil/header)
- **Roleta**: palco escuro nas 3 fases, alternativas em grid 2 col, topo da partida só com ✕/progresso/ofensiva (vidas/XP só no header), resumo com confete + anel de % + troféu por faixa
- **Simulados**: lista com filtros-pílula Todos/Em andamento/Concluídos e card de retomada em palco escuro; prova 2 colunas com grade teal/anel e timer coral; resultado com confete + anel + `/1000` ENEM + botão Rever; revisão com erro coral na alternativa E na grade, acerto lime
- **Perfil**: abas `Visão geral · Evolução · Configurações`; Visão geral com 4 caixas (Acertos/Simulados/Ofensiva/Estudo total — XP Total removido) e brilho na medalha mais recente; **gráfico de Evolução intocado** (regra estabelecida); Configurações em 2 colunas (conta, senha, switches notif/escuro/contraste, parametrizações, Termos/Sair/Excluir conta)
- **Planos/Loja**: re-skin com accent violet no Pro, moeda Lottie nos preços, seção "Pacotes de moedas" visual com "Em breve" (TODO backend)
- **Desafios**: página nova placeholder (ofensiva real + "desafios semanais em breve"; backend é Fase 8)

**Decisões de reconciliação (regras estabelecidas que prevaleceram sobre o handoff):**
- Avatar: somente galeria de avatares padrão (upload de arquivo NÃO reintroduzido — decisão do usuário; backend de upload continua ativo para os templates)
- Preferências existentes mantidas (3 toggles de notificação, nº questões, dificuldade, foco) — handoff pedia 1 toggle de notificação
- Anúncios por plano e telas de auth com visual próprio: mantidos
- Barra de XP em tempo real do header: mantida (funcionalidade estabelecida)
- `Diretivas_Claude_Cores_Simulado_Game.md` e a seção visual do DESIGN_SYSTEM.md antigo ficam SUPERSEDIDOS pelo Answer-Design-System.md

**TODOs deixados (sem inventar contrato):** alto contraste no backend; excluir conta (endpoint); termos de uso; compra de moedas

**Refinos pós-aceite (2026-06-12):**
- Limpeza do tema: −646 linhas de classes mortas em `_answer-theme.scss` (verificação de uso em templates + strings de TS; `.fmt-*` e blocos vivos preservados) + remoção dos blocos antigos da trilha/`.continue-card`/`.card-title` após o Início v2
- **Início v2 conforme "Handoff — Tela Início"**: hero com card de Ofensiva (chama Lottie, dias atuais + recorde via `longestStreak`); "Continuar trilha" alimentado pelas trilhas reais da Roleta (sessão ativa → em progresso; questões restantes + % reais; **estado vazio honesto** "Comece sua jornada" sem progresso falso); saudação com próximo nível real (`xpToNextLevel`)
- **`app-trail` (shared/components/trail)**: board 880×220 que **escala como unidade** via ResizeObserver (fallback resize), zigue-zague gerado do length (coordenada é layout, não dado), nós done ✓/current com **anel Lottie** + "Você está aqui"/locked, segmentos done→current = gold com fluxo animado, done→done = lime-deep; decorações 🎁/🏅 e faíscas; reutilizável (Início e Desafios)

**Validação:** build limpo + **141 testes frontend verdes** (backend intocado: 249)

---

### ⚠️ Fase 7 — Upload e Gestão de Questões (em andamento — área admin entregue via merge `feature/admin_module_backend`, 2026-06-15)

**Área do Administrador (`/admin`) — base completa:**
- Shell próprio (sidebar + topbar), fora do `MainLayout`
- `adminGuard` (frontend) exige role `ADMIN` na claim `roles` do JWT; autorização definitiva no backend (`@PreAuthorize("hasRole('ADMIN')")` + `SecurityConfig`)
- Bootstrap do primeiro admin via migration V25 (`grant_admin_to_owner` → `primaldevsdevs@gmail.com`)
- Páginas: Visão geral, **Provas**, Questões reportadas, Planos & preços, Usuários, Cupons, Configurações
- Planos/Config ainda usam `AdminDataService` (mock signals); **Provas, Usuários e Cupons já ligadas ao backend real**

**Backend — upload e gestão de provas (`/api/admin/provas`):**
- `AdminProvaController` + `AdminProvaService` + `ProvaUpload` (entity) + `ProvaUploadRepository`
- DTOs: `ImportExamRequest` ({exam, questions}), `ProvaUploadResponse`, `ProvaListItemResponse`, `ProvaDetailResponse`, `UpdateProvaStatusRequest`, `UpdateQuestionRequest`
- `POST /api/admin/provas` — multipart (`file` JSON ou PDF + `images[]`); JSON vira `exams + tags + questions + tags + answers` em **DRAFT**; PDF registra `REVIEW_REQUIRED` (extração manual). Limite 20 MB. Código duplicado → importa como cópia com sufixo
- `GET /api/admin/provas?status=` — lista uploads (mais recentes primeiro)
- `PATCH /api/admin/provas/{id}/status` — DRAFT | PUBLISHED | SCHEDULED (propaga ao `prova_uploads`)
- `GET /api/admin/provas/{id}` — detalhe para revisão (questões **com gabarito**)
- `PUT /api/admin/provas/{id}/questions/{questionId}` — editar enunciado/dificuldade/disciplina/alternativas (valida que há gabarito)
- Avisos de importação (questão sem enunciado, sem alternativas, sem gabarito) retornados ao admin
- Normalização: `difficulty` (EASY/MEDIUM/HARD ou Fácil/Média/Difícil), `language` (pt_br/en/es), `questionType` (single/multiple)

**Visibilidade ao aluno:**
- Coluna `exams.status` (DRAFT/PUBLISHED/SCHEDULED) — provas existentes ficam PUBLISHED; `GET /api/exams` filtra por `PUBLISHED`
- Provas importadas nascem **DRAFT** (invisíveis até publicar)

**Migrations (V25–V28):**
- V25 `grant_admin_to_owner` · V26 `create_prova_uploads_and_exam_status` (status + tabela `prova_uploads`) · V27 `add_duration_to_exams` · V28 `convert_question_enums_to_varchar` (language/question_type enum→VARCHAR)
- Reconciliação de numeração pós-merge (2026-06-15): duplicatas `convert_user_status`/`convert_subscription_status` da branch admin (V21/V22) removidas (idênticas às V23/V24 já aplicadas); admin renumerado V23→V25 … V26→V28. A migration de dados `V22__import_fuvest_2026_fase1` foi **perdida** (nunca commitada); linha órfã removida do `flyway_schema_history` local (dados da FUVEST seguem no banco). **Pendência:** recriar o seed da FUVEST 2026 a partir do JSON.
- **Front da tela Provas (upload + revisão `/admin/provas/:id/revisar`)** ligado aos endpoints reais via `admin-provas.service.ts`

**Revisão completa + múltipla escolha (branch `feature/admin_question_fix`, 2026-06-16, v0.13.0):**
- **Novos endpoints admin de provas:** `POST /{id}/questions` (adicionar questão em branco, 5 alternativas A–E), `DELETE /{id}/questions/{qid}` (remover questão), `PUT /{id}` (editar metadados: nome/banca/ano/dia/duração/tags), `DELETE /{id}` (excluir prova inteira — questões + alternativas + uploads)
- **Tela de revisão evoluída:** editor de metadados, add/remover questão e alternativa, alternar Única/Múltipla por questão, excluir prova e **modal de pré-visualização** renderizando a questão como o aluno vê (pipe `formatText` + MathJax), com gabarito destacado
- **`updateQuestion`** valida por tipo: `single` = exatamente 1 correta; `multiple` = ≥1
- **Múltipla escolha de ponta a ponta no simulado:**
  - `SubmitAnswerRequest` aceita `selectedOptionId` (compat) ou `selectedOptionIds` (lista); `QuestionResponse` expõe `questionType`; `AttemptAnswerDetailResponse` expõe `selectedOptionIds`
  - Correção: acerto = marcar **exatamente** o conjunto de corretas (parcial = erro). Resposta guarda o conjunto em `attempt_answers.selected_option_ids` (CSV) — **migration V36**
  - `QuestionOptionRepository.findCorrectByQuestionId` passou a retornar lista (corrige risco de 500 na revisão com 2+ corretas)
  - Frontend exec: seleção múltipla (checkbox lógico) + dica visual + retomada (F5) preservando o conjunto; revisão exibe todas as corretas/marcadas
- **Roleta bloqueia múltipla:** as 4 queries exclusivas da roleta (`countBySubject`, `findBySubjectWithOptions`, `findDistinctExamTypesBySubject`, `countDifficultiesBySubject`) filtram `questionType <> 'multiple'`; disciplina só com múltipla não vira trilha. `findDistinctSubjects` intocada (compartilhada com `AchievementEngine`)
- **Testes:** backend 269→**311** (admin +7, attempt +4, roleta +1, e os ajustes de assinatura); frontend +novos specs de service. Build de produção do frontend limpo

**Tela admin Usuários ligada ao backend (branch `feature/admin-usuarios-backend`, 2026-06-18):**
- **Backend** (`/api/admin/users`, ADMIN-only): `GET` lista usuários reais — plano resolvido pela assinatura mais recente, status canônico (ACTIVE/PENDING/INACTIVE/CANCELLED), "último pagamento" derivado de `subscription.startedAt` + preço do plano (não há tabela `payments` ainda) e **`planExpiresAt`** (expiração da assinatura vigente; `—` quando free/sem expiração); teto de segurança de 500 (log se truncado). `PATCH /{id}/plan` `{plan, reason, expiresAt?}` troca o plano **manualmente, sem cobrança**: `free` cancela a assinatura vigente; plano pago cria assinatura `ACTIVE` provider `ADMIN`. Auditoria via log estruturado (`event=admin_plan_changed`).
- **Cortesia (premium com expiração):** o `PATCH /{id}/plan` aceita `expiresAt` (LocalDate) — grava `subscription.expiresAt` (fim do dia, fuso BR); rejeita data no passado. Resolve o bug do premium concedido que ficava sem expiração. Frontend: modal de plano mostra "Expira em" (default hoje+30d, editável; em branco = sem expiração) para planos pagos.
- **Status da conta (`PATCH /{id}/status` `{status, reason?}`, ACTIVE|INACTIVE):** `INACTIVE` **suspende a conta** — `AuthService.login` e `refresh` passam a **bloquear conta suspensa** (antes `user.status` era puramente cosmético) e os refresh tokens são revogados (`revokeAllForUser`). `resolveStatus` dá precedência a INACTIVE sobre o status da assinatura. Pendente/Cancelado continuam derivados da assinatura (não setáveis aqui). Frontend: botão "Status" por linha + modal Ativo/Inativo com aviso.
- `AdminUserController` + `AdminUserService` + `AdminUserDtos` (`UserAdminResponse`, `ChangePlanRequest`, `ChangeStatusRequest`).
- **Frontend:** `admin-users.service.ts` (HTTP + mapeamento `free|pro|anual` ↔ ids reais, status canônico → pt, valor → `R$`, `changePlan` com `expiresAt`, `changeStatus`); `admin-usuarios.component` carrega do backend (loading/erro com retry), filtros client-side intactos, colunas Expiração + ações Plano/Status. `AdminDataService` (mock de usuários) mantido só para o spec.
- **Testes:** `AdminUserServiceTest` (**12 casos**: mapeamento free/premium/past-due/expiração, troca pago/free, cortesia com/sem expiração e data no passado, status inativo→revoga+precedência, reativar, status inválido, plano inválido, usuário inexistente). Suíte backend **328 verdes**; frontend build limpo.

**Tela admin Cupons ligada ao backend (2026-06-18):**
- **Stack nova** (não existia backend de cupons): migration **V37** `coupons` (code único, discount_pct 1–100, max_uses, used_count, valid_until, created_at) + `Coupon` (entity) + `CouponRepository`.
- **Backend** (`/api/admin/coupons`, ADMIN-only): `GET` lista (mais recentes primeiro), `POST` cria (normaliza código p/ maiúsculas; **409** se duplicado), `DELETE /{code}` remove (**404** se inexistente). `AdminCouponController` + `AdminCouponService` + `AdminCouponDtos` (`CouponResponse`, `CreateCouponRequest` com validações Bean Validation).
- **Frontend:** `admin-coupons.service.ts` (list/create/remove); `admin-cupons.component` carrega do backend (loading/erro com retry), cria/remove via API com feedback (409 → "código já existe"). Status (ativo/esgotado/expirado) segue derivado no front. `AdminDataService` (mock de cupons) mantido só para o spec.
- **Testes:** `AdminCouponServiceTest` (5 casos: cria/normaliza, duplicado→409, remove, inexistente→404, mapeia used). Suíte backend **333 verdes**; frontend **178 verdes**.

**Resgate de cupom no checkout (2026-06-18):**
- **Modelagem:** migration **V38** `coupon_redemptions` (ledger; `UNIQUE(coupon_id,user_id)` = 1 uso por usuário) + `CouponRedemption` (entity) + `CouponRedemptionRepository`.
- **`CouponService`** (`modules/coupons`): `validate(code,userId)` (404 inexistente / 400 expirado / 409 esgotado / 409 já-usado), `redeem(code,userId,planId)` (revalida + `used_count++` + ledger), `applyDiscount(base,coupon)` (HALF_UP, 2 casas).
- **Checkout:** `CheckoutRequest` ganhou `couponCode` (opcional); `BillingService.createCheckout` virou `@Transactional` — valida o cupom ANTES (cupom inválido bloqueia o checkout) e, **fora de produção, finaliza o resgate na hora** (incrementa + ledger); em prod fica deferido ao webhook (TODO), espelhando a Loja de moedas. **`GET /api/billing/coupons/{code}`** → preview (valida + desconto) para o cliente.
- **Frontend (tela Planos):** caixa de cupom (input + Aplicar/Remover, valida via API, mostra erro), preço com desconto nos cards pagos (original riscado + `cupom X (−Y%)`), e `couponCode` enviado no checkout. `FormsModule` adicionado ao componente; SCSS `.coupon-*`/`.price-old`/`.price-coupon`.
- **Limites (honestos):** o **valor com desconto não é aplicado à cobrança real do Asaas** (payment link ainda usa `plan.getPrice()`) e o resgate em **prod** ainda não é finalizado pelo webhook — ambos TODO de produção (gateway sandbox). Localmente o ciclo é completo e observável (used_count sobe, visível no admin Cupons).
- **Testes:** `CouponServiceTest` (7 casos: validar normaliza/404/expirado/esgotado/já-usado, resgatar incrementa+ledger, desconto), `CheckoutRequest` 3-arg propagado aos testes de provider, `BillingServiceTest` ganhou mocks de CouponService/Environment. Suíte backend **333 → 340 verdes**; frontend **178 verdes**.

**Imagens de questões no Cloudflare R2 (v0.16.0, 2026-06-18, commit `7fc4b14` na `main`):**
- `R2StorageService` (`modules/storage`, AWS SDK v2 `software.amazon.awssdk:s3`) — no-op sem credenciais (como Asaas/Brevo); `put` com `Cache-Control: immutable`. `R2Config` (`platform.r2.*`).
- `AdminProvaService.upload` agora **persiste** `images[]` em `questions/<nome>`, validando por magic bytes (`shared/image/ImageValidation`, extraída do `AvatarService`) e registrando em `question_assets` (migration **V39** + entidade/repo). `saveAndFlush` do upload antes dos assets (corrige FK).
- Novo `POST /api/admin/provas/{id}/images`; `DELETE` da prova apaga os objetos no R2.
- Frontend: `DriveImageService` **substituído** por `ImageUrlService` (resolve por convenção `${cdnBaseUrl}/questions/CODE.jpg`, sem `/api/images/map`); `cdnBaseUrl` nos environments; `FormatTextPipe` usa o novo resolver.
- `DriveToR2MigrationRunner` (flag `platform.r2.migrate-from-drive`) para migrar o acervo do Drive uma única vez.
- Validado local de ponta a ponta (200 na CDN `r2.dev`, content-type por magic bytes). Testes: backend **357** / frontend **183** verdes.

**TODOs de produção do R2 (não bloqueiam o dev):**
- **[TODO-R2-1] Domínio custom:** hoje usa a URL `r2.dev` (rate-limited / só dev, recomendação da Cloudflare). Em prod, conectar um domínio custom ao bucket e trocar `R2_PUBLIC_BASE_URL` (backend/.env) + `cdnBaseUrl` em `frontend/src/environments/environment.prod.ts` (hoje vazio).
- **[TODO-R2-2] Remover o Google Drive — ✅ FEITO (2026-06-24, branch `feature/provas_add_on`):** removidos `modules/images/DriveImageService`+`DriveImageController` e `modules/storage/DriveToR2MigrationRunner`; rotas `/api/images/map` e `/api/images/file/**` tiradas do `SecurityConfig`; bloco `google.drive.*` (application-dev.yml), `platform.r2.migrate-from-drive` (application.yml) e o campo `R2Config.migrateFromDrive` removidos; deps `google-api-services-drive` + `google-auth-library-oauth2-http` retiradas do `pom.xml`. **Login Google OAuth intacto** — usa o `JwtDecoder` do Spring (`spring-security-oauth2-jose`), não a lib do Drive. `.env.example`, README e guia de importação atualizados (imagens 100% via R2).

**Botões de upload de imagem na UI + fixes (v0.17.0, 2026-06-19, branch `feature/question_upload_imagem_and_ifx`, commit `28becc7`):**
- **UI de envio de imagens ao R2:** botão **"Imagens"** por linha na lista de uploads e, no dropzone "Imagens das questões", **seletor de prova + botão "Enviar imagens"** — ambos chamam `POST /api/admin/provas/{id}/images` (`AdminProvasService.addImages` + `AddImagesResponse`). Antes só dava para mandar imagens **bundladas** com a prova (e o botão ficava desabilitado sem arquivo de prova); agora dá para anexar imagens a uma prova **existente** pela UI. Validado de ponta a ponta (imagem → R2 → CDN 200; objeto removido ao excluir a prova).
- **Fix `deleteProva` (TransientObjectException 500):** carregava as questões com `JOIN FETCH` das opções e fazia bulk-delete delas → deixava `QuestionOption` gerenciadas órfãs que quebravam o flush. Trocado para `findByExamIdOrdered` (sem fetch). Validado em runtime (DELETE 204). O teste unitário não pegava (mocks).
- **Vidas em minutos:** `gamification.hearts.reset_interval_hours` → `gamification.hearts.reset_interval_minutes` (admin pediu controle mais fino). `HeartsService` usa `ChronoUnit.MINUTES`; migration **V40** renomeia a chave, converte o valor (×60, preservando a duração) e atualiza a descrição. Vale para **novas** janelas de recarga (janelas em andamento mantêm o tempo antigo). Obs.: `RoletaConfig.regenSec` (300s) segue como dado morto exposto na API.
- Testes: backend **357** / frontend **184** verdes.

**Denúncia de questões + cupom no gateway + dashboard admin (v0.18.0, 2026-06-19, branch `feature/fase7-admin-backend-cupom`):**
- **Feature de denúncia (ponta-a-ponta):** migration **V41** (`question_reports`, UNIQUE por questão+aluno) + entity/repo; aluno reporta via **botão "Reportar"** no simulado (`POST /api/questions/{id}/report`, motivo + comentário, upsert idempotente que reabre OPEN); admin modera em `/api/admin/reported-questions` (`GET` agregado por questão/motivo predominante + `POST /{id}/resolve` **revisar** dispensa / **remover** exclui a questão limpando os FKs RESTRICT de `attempt_answers`/`roleta_session_answers`/opções). Frontend: `admin-conteudo` ligado ao backend real (loading/erro/retry) + badge da sidebar com contagem real (`AdminReportsService`). Telas admin **Planos & preços e Configurações já estavam reais** (o "mock" do PROGRESSO estava desatualizado).
- **Cupom no gateway Asaas (fecha os 2 TODOs):** `externalReference` agora carrega `userId|planId|couponCode`; `AsaasPaymentProvider` **aplica o desconto** no valor do payment link (`couponService.applyDiscount`); `AsaasWebhookTranslator` parseia 3 partes e propaga o código via `WebhookPayload.metadata`; `BillingService.activateSubscription` finaliza o resgate em produção via novo `CouponService.redeemDeferred` (**idempotente** a reentregas).
- **Dashboard admin (Visão geral) real:** `GET /api/admin/dashboard` (ADMIN). **Operacional** (banco): usuários total/novos 7d/30d, ativos hoje (DAU real), assinaturas ativas + receita mensal estimada (anual /12), tentativas hoje/semana/total, simulados/publicados, questões, denúncias pendentes, cupons ativos, assinaturas por plano. **Observabilidade** (Micrometer, sem Prometheus): requisições, erros 4xx/5xx, taxa de erro, latência média, donut de status, top endpoints, JVM, uptime, pool HikariCP. Séries 60min/DAU temporal/logs ao vivo ficam **"Em breve" (Fase 9 — Prometheus/Loki)**, sinalizado por `timeSeriesAvailable`/`liveLogsAvailable`. Novos métodos de repo (`countByCreatedAtAfter`, `findByStatus`, `countByStartedAtAfter`, `countDistinctActiveUsersSince`, `countByStatus`).
- **Testes:** backend **357 → 376** (QuestionReport aluno/admin, `redeemDeferred`, desconto no link + parsing 3-partes, `AdminDashboardServiceTest` com `SimpleMeterRegistry`); frontend **184 → 189**; build de produção limpo.

**Add-on de provas (v0.20.0, 2026-06-24, branch `feature/provas_add_on`, commit `ad4c948`):**
- **Comentário por alternativa:** coluna `answers.comment` (migration **V43**) + `QuestionOption.comment`; o import (Inserir prova) carrega o `comment` de cada alternativa do JSON. Na **revisão do simulado** mostra o comentário da alternativa **correta** (sempre) e, se o aluno errou, o da **errada que ele marcou**; oculto durante a prova (só `FINISHED`, via `showCorrect`). Editável na revisão do admin (`ProvaDetailResponse.Answer`/`UpdateQuestionRequest.AnswerInput` levam `comment`).
- **Editar provas (nova página admin):** item de menu "Editar provas" (Conteúdo) lista **todas** as provas do sistema (inclusive seedadas que nunca passaram por upload), com **busca** (nome/código) e **filtro de status**; botão Editar abre a tela de Revisar existente. `GET /api/admin/provas/exams` (`ExamRepository.findForAdmin` + `ExamListItemResponse`).
- **Métricas de provas (nova página admin):** item de menu "Métricas de provas" (Conteúdo) com tabela por prova — **acessos** (tentativas iniciadas), **usuários distintos**, **concluídas**, **% média**; ao selecionar, **gráfico de acessos por dia** (ApexCharts, colunas) com seletor de período **7/30/90d**. `AdminMetricsController`/`AdminMetricsService` + `GET /api/admin/metrics/exams` e `/exams/{id}/access?days=` (agregação por prova + série diária agrupada em fuso BR).
- **Testes:** backend **404 → 408** (`AdminMetricsServiceTest`, `listExams`); frontend **196 → 197**; builds limpos.

**Imagens 100% via R2 — Google Drive removido (v0.21.0, 2026-06-24, branch `feature/provas_add_on`, commit `de817d7`):**
- Fecha o **[TODO-R2-2]**: removidos `DriveImageService`/`DriveImageController` e `DriveToR2MigrationRunner`; rotas `/api/images/map` e `/api/images/file/**` tiradas do `SecurityConfig`; config `google.drive.*`, `platform.r2.migrate-from-drive` e `R2Config.migrateFromDrive` removidos; deps `google-api-services-drive` + `google-auth-library-oauth2-http` retiradas do `pom.xml`. Imagens das questões servidas **exclusivamente** pela CDN do Cloudflare R2. **Login Google OAuth intacto** (usa o `JwtDecoder` do Spring). Backend **408** verdes; `/api/images/map` → 403. *(detalhe também no TODO-R2-2 acima.)*

**Moderação de questões reportadas — detalhe, preview, correção e histórico (v0.22.0, 2026-06-27, branch `feature/provas_add_on`, commit `68e8d11`):**
- Evolui a fila de moderação (`/admin/conteudo`): **detalhe expansível** por questão (quebra por motivo + comentários individuais dos alunos — campo `question_reports.comment` antes nunca exibido); **pré-visualização** da questão como o aluno vê (modal reusado da revisão de provas; estilos `.pv-*` movidos para `_admin-theme.scss`); botão **"Corrigir questão"** abre a revisão da prova já rolando/destacando a questão (`?question=`); aba **Histórico** com denúncias resolvidas (revisada/removida, data e quem resolveu).
- **Backend:** migration **V44** `question_report_resolutions` (auditoria; sobrevive à exclusão da questão); `GET /api/admin/reported-questions/{id}` (detalhe) e `/history`; o resolve grava snapshot/auditoria. `AdminReportService` injeta `UserRepository` (nome do aluno).
- **Testes:** backend **408 → 411**; frontend **197 → 199**; build de produção limpo.

**Seleção de língua estrangeira (v0.23.0, 2026-06-28, branch `feature/prova_selecao_lingua`, commit `611f6bb`):**
- **Flag por prova:** migration **V45** (`exams.has_language_selection` + `exam_attempts.selected_language`); `Exam.hasLanguageSelection`. Marca provas tipo ENEM/FUVEST em que o aluno escolhe a língua estrangeira (inglês/espanhol).
- **Admin:** o import JSON aceita `exam.hasLanguageSelection` (`ImportExamRequest.Exam`); editável na **revisão da prova** (checkbox em "Dados da prova", `PUT /api/admin/provas/{id}` via `UpdateProvaMetadataRequest`); exposto no detalhe (`ProvaDetailResponse`).
- **Aluno:** seletor de idioma (🇬🇧 Inglês / 🇪🇸 Espanhol, inglês default) **direto no card** do simulado; `POST /api/exams/{id}/attempts` passou a aceitar `{ language }` (`StartAttemptRequest`); `ExamListResponse.ExamSummaryDto.hasLanguageSelection` informa o front.
- **Filtragem + correção:** a tentativa grava `selectedLanguage`; `getQuestion`, `getAttemptAnswers`, a contagem de `totalQuestions` e a correção/TRI passam a considerar **apenas** as questões neutras + a língua escolhida (a outra some). Classificação da língua por **`option_text`** (`ingles`/`espanhol`, convenção do seed) com fallback para `language` (en/es) e sufixo `_ING`/`_ESP` do código — centralizada em `QuestionLanguageUtil`. A contagem no card mostra neutras + a maior das duas línguas.
- **Testes:** backend **411 → 414** (filtragem por língua, 400 sem língua, ocultação da outra língua); frontend **199** (specs existentes ajustados, sem novos); builds limpos.

**Pendente da Fase 7:**
- ✅ **Extração automática de PDF — FEITO (v0.30.0, LeitorPdf):** upload de PDF cria a prova em DRAFT (extração por colunas + gabarito + metadados). Fallback `REVIEW_REQUIRED` só quando nada é segmentado. Ver "Onde Paramos" v0.30.0. *(Fase 2/LLM para fórmulas/imagens segue futura.)*
- Re-importar/seedar a FUVEST 2026 (JSON será fornecido pelo usuário)
- **Todas as páginas admin estão ligadas ao backend** (Dashboard/Provas/Conteúdo/Planos/Usuários/Cupons/Config). As séries/logs ao vivo do Dashboard dependem da observabilidade da Fase 9.

---

### ✅ Fase Extra — Fale Conosco (v0.24.0, 2026-06-28, branch `feature/fale_conosco`)

Canal de contato do usuário com resposta do admin por e-mail.

**Página pública (`/fale-conosco`):**
- Aberta a qualquer pessoa (sem login): nome, e-mail, **tema** (select) e mensagem; pré-preenche nome/e-mail se o usuário estiver logado. Componente `modules/contact` (form reativo), reusa o visual `.auth-page`.
- Link em **login**, **cadastro** e **Perfil → Configurações → Conta**.
- `GET /api/contact/topics` e `POST /api/contact` são **públicos** (`SecurityConfig`), com **rate limit** de 5/min por IP (`RateLimitFilter`).

**Admin (`/admin` → Negócio → Fale Conosco):**
- Tela com abas **Pendentes / Respondidas**; cada mensagem mostra tema, remetente, data e texto. Responder grava a resposta, marca como `ANSWERED` e **envia e-mail ao remetente** (`EmailProvider.sendContactReply` — Brevo em prod, Mock loga em dev).
- **Badge** de pendentes na sidebar (mecanismo de badge generalizado: `reports` | `contact`).
- `GET /api/admin/contact-messages?status=`, `POST /{id}/reply`, `GET /count` (ADMIN-only).

**Backend:** módulo `contact` (`ContactMessage`, repo, `ContactService` + `ContactController` públicos), `AdminContactService`/`AdminContactController`, `ContactTopics` (fonte única dos 7 temas), migration **V46** `contact_messages` (status PENDING/ANSWERED, `reply`, `replied_by/at`, `user_id` opcional).

**Testes:** backend **414 → 423** (`ContactServiceTest`, `AdminContactServiceTest`); frontend **199**; builds limpos. Validado end-to-end (envio público grava PENDING; tema inválido → 400; topics público OK).

---

### ⚠️ Fase 8 — Gamificação & Economia (em andamento — branch `feature/fase-8-gamificacao`, 2026-06-15)

Modelagem completa em `docs/FASE_8_GAMIFICACAO_MODELAGEM.md`.

**Parâmetros editáveis em runtime (app_settings):**
- Migration V29: tabela `app_settings` (`setting_key`/`setting_value`/`value_type`) + seeds de gamificação/economia
- `AppSetting` + `AppSettingRepository` + `SettingsService` (cache + getters tipados `getInt/getBool/getZone`; invalida no save)
- `AdminSettingsController` `GET/PUT /api/admin/settings` (ADMIN) — editor genérico no painel
- Chaves: reset de desafios (5h), fuso BR, desempate do ranking, custo do simulado (150), máx. corações (5), intervalo de recarga de corações (5h), moedas por acerto na roleta (4), moedas do login diário (10), `feature.coin_store_enabled`

**Economia de moedas (ledger):**
- Migration V30: `coin_transactions` (ledger imutável) + coluna `user_progress.hearts_reset_at`
- `CoinService` (crédito/débito atômico, saldo em `user_progress.coins` + ledger; 402 quando sem saldo)
- Roleta e login diário passam a creditar pelo ledger (valores configuráveis)

**Mecânica de corações (vidas por usuário — Free):**
- `HeartsService`: Free perde 1 coração por erro na Roleta; Premium ilimitado; recarga por janela parametrizável (refill preguiçoso na leitura) + `HeartsRefillJob` (`@Scheduled`, `@EnableScheduling`, fuso BR)
- `GET /api/roleta/hearts`; `PlanResolverService.isPremium`
- Frontend: ao zerar corações → vai para `/planos` com **contador regressivo em tempo real**; animação Lottie de **coração partido** no centro (figura igual à do header) ao perder vida; header atualiza na hora

**Gate econômico (Free × Premium):**
- Simulado: Premium grátis; Free paga o custo configurável (150 moedas) ao iniciar — **HTTP 402** + alerta "Moedas insuficientes…" → `/planos`; reaproveita tentativa `IN_PROGRESS` (não cobra duas vezes); débito reflete no header em tempo real
- Lista de simulados mostra o custo por card (moeda Lottie / "Grátis") e "Continuar" para provas com tentativa em andamento (todas listadas)
- Filtros da Roleta (Prova/Dificuldade) → **Premium-only** (Free vê upsell); flag em `RoletaConfigResponse.filtersPremiumOnly`

**Loja de moedas:**
- Migration V31: `coin_packages` (+ seed dos pacotes do protótipo); Migration V32: seed `feature.coin_store_enabled`
- `CoinStoreService`/`CoinStoreController`: `GET /api/coin-packages`, `POST /api/billing/coins/checkout`. Local (dev) credita na hora; gateway real (Asaas avulso + webhook COINS) é **TODO de produção**. Respeita a flag `feature.coin_store_enabled`
- Frontend: tela de Planos lista pacotes reais e habilita a compra (saldo do header atualiza)

**Painel Admin parametrizável (ligado ao backend real):**
- **Configurações**: editor genérico de `app_settings` (INT/BOOL/STRING) + card "Conceder moedas/vidas" por e-mail (`POST /api/admin/users/grant`); flags mock e broadcast removidos (a flag real da Loja vive no editor)
- **Planos & preços**: preço/ativo por plano (`PATCH /api/admin/plans/{id}`) e preço dos pacotes (`PATCH /api/admin/coin-packages/{id}`) — `AdminEconomyController` + `AdminEconomyService`
- Espaçamento entre cards corrigido em todas as telas admin

**Correções de trilha (auto-cura):**
- `DashboardService` deriva o nó atual quando não há `CURRENT` (trilha antiga de 5 nós concluída antes da expansão V20 → 10) e `TrailService.advance` se auto-cura no próximo avanço

**Migrations:** V29 `app_settings` · V30 `coin_transactions` + `hearts_reset_at` · V31 `coin_packages` · V32 `feature.coin_store_enabled`

**Testes:** backend **283** verdes (novos: `HeartsServiceTest`, `CoinStoreServiceTest`, `AdminEconomyServiceTest`, +gate em `AttemptServiceTest`); frontend **171** verdes.

**Pendente da Fase 8 (base):**
- ✅ **Power-ups na Trilha + Nível da Trilha** — FEITO (v0.90.0, branch `feature/ajuste-gerais_gamificacao_trilha1_seo`):
  Nível da Trilha (global + por trilha, curva 5→13), 4 power-ups sorteados no level-up com splash + dobrar via AD
  (Free) / auto-dobro (Premium), inventário compartilhado e catálogo parametrizável no admin (`/admin/powerups`).
  Migrations V72 (questionCode do JSON na revisão) + V73 (níveis/power-ups). Ver "Onde Paramos". *(Falta: viés de
  dificuldade por Nível da Trilha e rewarded ad real.)*
- ✅ **Ranking** real — FEITO (v0.46.0, branch `feature/desafios`): fundação genérica `ranking_entries`
  (board+ciclo, MAX/ADD) + `GET /api/ranking/{board}` + placar com foto/hover na tela Desafios. Ver
  "Onde Paramos" (Desafios). *(Ranking global por XP contínuo segue possível como board extra futuro.)*
- ✅ **Desafios/metas** — FEITO: 3 **dinâmicas** (Desafio Diário, Morte Súbita, Maratona — v0.46–0.48) +
  **motor do aluno** das metas do admin (v0.49.0): `user_challenges` (progresso × meta × ciclo, reset lazy),
  hooks por evento (roleta/simulado), crédito idempotente de XP/moedas e card no `/desafios`. CRUD admin de
  `challenges` já existia (v0.29.0). Ver "Onde Paramos" (motor de metas).
- **Asaas avulso** para compra de moedas em produção (local funciona via crédito imediato)
- Painel admin: Conteúdo / Dashboard ainda em mock (Usuários e Cupons já ligados)

---

### ✅ Fase 8 (cont.) — Conquistas, celebração e correção do timer (concluída — merge em `main`, 2026-06-16)

Continuação da Fase 8. **Desafios ficaram de fora** (regras não definidas) e as **demais telas admin ficam com o colega**.

**Motor de conquistas (desbloqueio automático):**
- `AchievementEngine` (shared/service) avaliado ao **finalizar simulado**, **finalizar/abandonar roleta** e **a cada resposta na roleta**; desbloqueio idempotente via `XpService.unlockAchievement` (credita o XP da medalha).
- Medalhas ativas: Decolagem (3 simulados), Maratonista (5 em 7 dias), Perfeccionista (100%), Precisão 95%, ENEM Ouro (ENEM 80%+) e Bronze (concluir ENEM) — *generalizadas; por ano virão depois*, Consistente (streak 7 — **corrige o bug `streak_7`→`consistente` no XpService**), Streak 30, Incansável (1000 questões), Velocista (50 respostas <30s), Explorador (todas as matérias), Aprovado (trilha completa), Diamante (nível máximo), Gênio (20 acertos seguidos), Preciso de Ajuda (5 erros seguidos).
- Migration **V33**: `roleta_sessions.correct_streak` + `wrong_streak` (sequência crua, não zera ao subir de dificuldade).
- Diferidas: por matéria específica (Biologia/Geopolítica/Física/Bhaskara), trilhas nomeadas (Cálculo I/Geometria/Literatura), por horário (madrugada/fim de semana), ENEM por ano.

**Celebração animada (substitui o toast):**
- `AchievementCelebrationComponent` (montado na raiz do app) + `AchievementCelebrationService` (fila): overlay central ~2,5s com confete + anel + **emoji da conquista** + nome + XP; **carrossel** (dots, contador, ✕ por card) quando várias de uma vez.
- Backend `UnlockedAchievement` ganhou `icon`; respostas de finish (simulado/roleta) e de submit (roleta) retornam `unlockedAchievements`.

**Medalhas no Perfil:**
- Card compacto **com scroll** (igual "Conquistas recentes"); **ordenadas**: desbloqueadas primeiro, por data (mais recente na frente), depois bloqueadas.
- **Painel de hover gamificado** (tooltip flutuante via JS, escapa o scroll): Desbloqueado (como conquistou + data) / Bloqueado (como desbloquear).
- "Conquistas recentes" passou a listar as **medalhas recebidas** (emoji + data, recente primeiro).
- Backend `DashboardResponse.AchievementDto` ganhou `description` + `unlockedAt`.

**Correção do timer do simulado no F5 (estrutura Opção B — Snapshot + pausa real):**
- Migration **V34**: `exam_attempts.timer_updated_at` + `timer_running`. Tempo restante = `time_remaining_seconds − decorrido desde timer_updated_at` (se rodando); pausado = congelado.
- Endpoints **`POST /api/attempts/{id}/resume`** (iniciar/continuar/F5: recalcula, faz checkpoint e retoma) e **`POST /api/attempts/{id}/pause`** (congela, server-computed). `startAttempt` inicializa o snapshot.
- Frontend: a tela de execução chama `resume` ao abrir (fonte autoritativa, à prova de F5); **sem heartbeat**; cronômetro por deadline só para exibição. Pausar congela; sair sem pausar deixa correr.
- **Imposição do prazo no servidor (v0.25.0, 2026-07-02, branch `feature/fix_time_simulado`):** o encerramento por tempo deixou de depender do cliente — `submitAnswer` rejeita respostas após o prazo (400, sem gravar) e `resumeAttempt` **auto-encerra** a tentativa expirada ao reabrir (retorna `FINISHED`). `finalizeAttempt` extraído (reusado pelo finish normal e pelo automático); `timeIsUp` só vale com duração > 0 (prova sem tempo não expira; pausada não conta). Ao zerar o cronômetro, o front avisa e **finaliza o simulado** (tela de resultado); reabrir tentativa expirada volta à lista; bloqueia marcações pós-tempo. Backend **425**.

**Compra de corações com moedas (modal, substitui o redirect para Planos) (2026-06-16):**
- Antes, ao zerar os corações (Free) a Roleta redirecionava para `/planos`. Agora abre um **modal** que oferece comprar mais corações com moedas e **retoma de onde parou** (continuar a partida ou iniciar a trilha pendente) após a compra.
- **Seleção + confirmação:** o usuário **seleciona** uma oferta (avulso ou pacote) e confirma no botão **"Comprar corações"** (mostra o custo); nada é debitado ao só clicar na oferta. Pré-seleciona a melhor oferta que o saldo cobre.
- Preços **parametrizáveis** (`app_settings`, editor do Admin) — Migration **V35**: `gamification.hearts.buy_single_cost` (50), `gamification.hearts.buy_pack_cost` (200), `gamification.hearts.buy_pack_size` (5). Pacote de 5 a 200 = **desconto de 20%** sobre 5×50 (calculado e exibido no modal).
- Backend: `POST /api/roleta/hearts/buy` (`{pack: "single"|"pack"}`) → `RoletaService.buyHearts` debita pelo `CoinService` (novo tipo de ledger `HEARTS_PURCHASE`; **402** se sem saldo) e credita via `HeartsService.addPurchased` (limitado ao máximo, limpa a janela de recarga). Premium é rejeitado (corações ilimitados). Preços/quantidade expostos no `GET /api/roleta/config` (`heartSingleCost`/`heartPackCost`/`heartPackSize`).
- Frontend: modal em `roleta.component` com ofertas selecionáveis, botão de confirmar, saldo de moedas, contador da recarga grátis e CTAs "Assinar Premium"/"Agora não" (recusar encerra com resumo parcial). 402 mostra "moedas insuficientes". Header (moedas + vidas) atualizado em tempo real após a compra.

**Contador de recarga + correção de estado órfão (2026-06-16):**
- O tempo até a recarga grátis voltou a aparecer: agora é um **cronômetro global** carregado ao entrar na Roleta (`GET /api/roleta/hearts` no `ngOnInit`) e mostrado em **dois lugares** — no modal (abaixo de "Você tem X moedas") e no card "Ofensiva diária" da tela de seleção (abaixo de "Pratique hoje…"), sempre que houver janela ativa (`secondsToReset > 0`).
- **Bug de fundo corrigido:** usuários podiam ficar com `lives=0` e `hearts_reset_at=NULL` (sem janela → sem recarga e sem contador). Causa: a janela só era agendada ao gastar o coração estando **cheio**; uma compra parcial (avulso) zerava a janela e o erro seguinte travava o estado. Correções no `HeartsService`: `consumeOnWrong` agenda a janela sempre que ficar **abaixo do máximo**; `addPurchased` mantém a janela quando ainda abaixo do máximo (só limpa ao encher); e `RoletaService.getHearts` **auto-cura** (novo `statusEnsuringWindow`) registros órfãos na leitura. Validado end-to-end (estado travado → `GET /hearts` agenda a janela e persiste).

**Testes:** backend **289 → 298** verdes (5 em `RoletaServiceTest`: compra pacote/avulso, saldo insuficiente 402, Premium rejeitado, pacote inválido; +4 em `HeartsServiceTest`: janela órfã ao errar, auto-cura, compra até o máximo/parcial); frontend **172 → 173** verdes (`buyHearts` em `roleta.service.spec`).

> **Status:** ✅ concluída — validada (backend verde / frontend 173 verdes), commitada e **mergeada na `main`** (v0.12.0, commit `80514b6`, 2026-06-16).

### ⏳ Fase 9 — Deploy e Observabilidade (iniciada — scaffolding de infra, 2026-06-16)

**Decisões tomadas:**
- **Frontend:** Cloudflare Pages (build estático do Angular, deploy por push na `main`).
- **Backend:** Docker na VPS Hostinger, atrás da Cloudflare via **Cloudflare Tunnel** (`cloudflared`) — origem sem portas expostas ao host.
- **Registry da imagem:** **GHCR** (`ghcr.io/primaldevsdevs/projectanswer-backend`).
- **CI/CD:** GitHub Actions — CI roda `mvn test` + `ng test`/build em todo push/PR; CD builda a imagem e faz deploy SSH na VPS após o CI verde.

**Artefatos criados:**
- `backend/Dockerfile` (multi-stage Maven→JRE 21, usuário não-root, HEALTHCHECK no `/actuator/health`) + `backend/.dockerignore`
- `docker-compose.yml` (serviços `backend` + `cloudflared`, rede interna `edge`, backend sem portas publicadas) + `.env.prod.example`
- `.github/workflows/ci.yml` (backend perfil `test`/H2 + frontend build/test)
- `.github/workflows/deploy.yml` (build/push GHCR + deploy SSH; usa secrets `VPS_HOST/VPS_USER/VPS_SSH_KEY/VPS_DEPLOY_DIR`)

**Decisões de deploy fechadas (2026-07-13, v0.33.0, branch `chore/deploy-scaffolding-fixes`):**
- **Domínio:** marca ainda indefinida → **lançamento público segurado**. Caminho preparado para um
  **staging sem domínio** (Cloudflare Pages `*.pages.dev` + quick tunnel `trycloudflare`) para validar o
  pipeline ponta a ponta antes de fechar a marca. Registrar via **Cloudflare Registrar** quando o domínio existir.
- **VPS:** ainda **não contratada** → especificação recomendada registrada (Hostinger **KVM 2**, 2 vCPU / 8 GB,
  Ubuntu 24.04, só SSH aberto — o Neon é externo, não roda banco na VPS).
- **Pagamento:** **soft-launch grátis** → Asaas produção **desligado** (MockPaymentProvider assume; ninguém é cobrado).
- **Runbook completo:** `docs/DEPLOY_RUNBOOK.md` (spec da VPS, provisionamento Docker, túnel com/sem domínio,
  Pages, tabela de secrets [onde gerar × onde colar], smoke test, rollback, checklist de "virar público").
- **Dois bugs de scaffolding corrigidos:** (1) `.env.prod.example` usava `CF_R2_*` — o backend lê `R2_*`
  (R2 ficaria em no-op silencioso, imagens sumiriam); (2) `docker-compose.yml` **não repassava** `R2_*`,
  `BREVO_*`, `MAIL_*` nem `APP_BASE_URL` ao container → e-mail de confirmação e imagens quebrariam em prod
  mesmo com o `.env` preenchido. Ambos corrigidos.

**Observabilidade implementada (2026-07-13, v0.34.0, branch `feature/fase9-observabilidade`):**
- **Base Prometheus (backend):** `micrometer-registry-prometheus`; expostos `/actuator/prometheus`,
  `/metrics`, `/info` (health já era); tag `application=platform-backend` e histograma de latência
  (`http.server.requests`). Verificado: `/actuator/prometheus` → 200 com 471 métricas.
- **Stack local:** `docker-compose.observability.yml` + `observability/` (Prometheus raspa o backend no
  host via `host.docker.internal:8080`; Loki single-binary; Grafana com datasources + dashboard
  "Answer — Backend Overview" provisionados). **Só dev/validação** — não faz parte do compose de produção.
- **Sentry:** backend `sentry-spring-boot-starter-jakarta` 8.48.0 (no-op sem `SENTRY_DSN`, config
  `sentry.*` em application.yml); frontend `@sentry/angular` **lazy** (sem DSN o SDK nem entra no bundle —
  inicial voltou de 569 kB → 421 kB). DSNs ainda pendentes (só ativam o envio real).
- **Séries/logs do Dashboard admin acesos:** `PrometheusQueryClient` (req/min 60min) + `LokiQueryClient`
  (últimas 50 linhas) + appender **loki4j** (ativo só com `LOKI_URL`, via `<if>`/janino no logback).
  As flags `timeSeriesAvailable`/`liveLogsAvailable` acendem com a stack no ar; sem ela degradam a
  "Em breve" (resiliente — falha na query devolve vazio, nunca quebra o dashboard). DTO estendido
  (`reqPerMinSeries`/`recentLogs`) + render no front (gráfico de área + stream de logs).
- **Config:** `platform.observability.{prometheus-url,loki-url}` (env `PROMETHEUS_URL`/`LOKI_URL`);
  `SENTRY_DSN`/`PROMETHEUS_URL`/`LOKI_URL` repassados no `docker-compose.yml` e documentados em
  `.env.example`/`.env.prod.example`. Doc: **`docs/OBSERVABILIDADE.md`**.
- Testes: backend **495** verdes / frontend **206** verdes; build de produção limpo. Stack Docker validada
  por revisão de config (Docker ausente na máquina local).

**Pendente da Fase 9:**
- Contratar a VPS (KVM 2), instalar Docker, criar o túnel no Zero Trust, preencher `.env` e cadastrar os secrets no GitHub (`VPS_HOST/VPS_USER/VPS_SSH_KEY/VPS_DEPLOY_DIR`)
- Provisionar Neon de produção (banco separado do dev) + criar keys de Brevo e R2
- Sentry: obter os **DSNs** (backend + frontend) para ativar o envio real (SDKs já integrados, no-op sem DSN)
- Subir a stack de observabilidade na VPS + **hardening de `/actuator/prometheus`** na borda (ver `docs/OBSERVABILIDADE.md` §5)
- Fechar a Fase 2.1 na borda: WAF, Turnstile, rate limiting por rota, CSP/HSTS/`frame-ancestors`, URL fixa do webhook Asaas + chaves de produção
- Alertas: **regras Prometheus + Alertmanager prontas** (backend down, 5xx, 401/403, 429, latência,
  webhook, reset de senha, heap, pool) — falta **conectar o canal real** (e-mail Brevo SMTP ou Slack)
- Healthcheck: **Blackbox Exporter (black-box self-hosted) pronto** — falta o **monitor verdadeiramente
  externo** (Cloudflare Health Checks apontando para a URL pública), que depende do deploy
- Validar o build da imagem (sem Docker no ambiente local; será exercido no CI)

### ❌ Fase 10 — App Mobile (Flutter)
### ❌ Fase 11 — IA Preparada (última fase)

---

## Escopo Pré-Deploy — Novas Fases (planejadas 2026-07-15)

Alterações "consideráveis" pedidas antes do deploy público. Ordenadas por **prioridade de lançamento**
e anotadas com a **complexidade** relativa. Nenhuma implementada ainda — este bloco é o contrato de
escopo. Decisões de produto já travadas com o usuário estão marcadas como **[decisão]**.

Sequência recomendada (prioridade): **PD-1 → PD-2 → PD-3 → PD-4 → PD-5**.

---

### ✅ Fase PD-1 — Rebranding "Sapiamente" (prioridade 1 · complexidade BAIXA) — feito (2026-07-15, branch `feature/rename-sapiamente`)

O produto passa a se chamar **Sapiamente** (encerra a decisão pendente "nome do produto" em
`DECISOES_PRODUTO.md`, agora marcada como definida).

**Feito (só superfícies visíveis ao usuário; internos/pacotes/tabelas intocados):**
- Frontend: `<title>` (`index.html`), título da rota da landing (`app.routes.ts`), marca na **topbar**
  e na **topbar admin**, **landing** (badge/hero aria-label, `<b>Sapiamente</b>`, "Na Sapiamente",
  "Agora, na Sapiamente", rodapé "© Sapiamente"), marca da **roleta guest**, e os textos de
  **compartilhamento** (roleta + perfil) que citavam a marca.
- Backend (e-mails): `EmailConfig.fromName` → "Sapiamente" + `from` default `no-reply@sapiamente.local`
  (e o default `MAIL_FROM` no `application.yml`), assunto do e-mail de boas-vindas ("Bem-vindo ao
  Sapiamente") e assinatura do Fale Conosco ("Equipe Sapiamente"). `BrevoEmailProviderTest` alinhado.
- Docs: `DECISOES_PRODUTO.md` (nome definido + removido dos pendentes).
- **Intencionalmente NÃO alterados** (dev/ops/histórico, não vistos pelo usuário): nomes de pacote Java
  `com.platform.*`, tabelas/schema, arquivos/classes `_answer-theme.scss`/`.answer-*`, dashboard
  Grafana "Answer — Backend Overview", assets `projeto-answer-*.png` (só o `alt` mudou) e docs
  históricos (`Answer-Design-System.md`, handoffs, PROGRESSO anterior).
- **Verificação:** build de produção do frontend limpo (bundle OK) e `BrevoEmailProviderTest` verde.

**Decisão registrada (para referência):** Rename **completo** — não apenas copy visível.
- **Escopo visível:** todo texto de UI, `<title>`/meta, `manifest`/favicon/PWA, landing (`/`),
  e-mails transacionais (boas-vindas, confirmação, resposta do Fale Conosco, assinatura/moedas),
  telas de auth, rodapé/versão, mascote/logo onde houver o nome antigo.
- **Escopo técnico (opcional, avaliar risco):** como pacotes Java, schema e tabelas **nunca**
  acoplaram a marca (decisão original de `DECISOES_PRODUTO.md`), o rename **não** precisa tocar em
  banco. Manter `study-platform`/nomes neutros nos internos; trocar só onde o nome aparece ao usuário.
- **Riscos:** baixo. Cuidar de textos hardcoded espalhados (grep por strings antigas), assets de
  e-mail e o `application=platform-backend` (tag de métrica — pode manter ou renomear).
- **Docs a atualizar:** `DECISOES_PRODUTO.md` (marcar nome definido), README.

---

### ⏳ Fase PD-2 — Trilha (ex-Roleta) alinhada à Trilha de Progresso (prioridade 2 · complexidade MÉDIA)

Renomear **Roleta → Trilha** e amarrar o desbloqueio ao XP da trilha de progresso. Une os itens
"roleta vira trilha" e "barra de progresso de XP nas trilhas travadas".

- **[decisão] Rename completo:** rota `/roleta`→`/trilha` (com redirect de compat), endpoints
  `/api/roleta/**`→`/api/trilha/**`, módulos/DTOs/serviços (`RoletaService`→`TrilhaService`, etc.) e
  tabelas `roleta_sessions`/`roleta_session_answers`/`roleta_trilhas`/`roleta_subject_overrides`
  → `trilha_*` via **migration de rename** (`ALTER TABLE ... RENAME`, preserva dados). Atualizar
  `PublicRoletaController` (`/api/public/roleta`→`/api/public/trilha`) e a landing/`/roleta-demo`.
  ⚠️ **Alto retrabalho de testes** (specs `roleta.*`) e risco de quebrar sessões ativas — fazer com
  a suíte como rede e migração idempotente.
- **[decisão] Desbloqueio por XP com limiar:** trocar o modelo atual (por **posição/nó** da trilha de
  progresso, `TrailService.reachedPosition`) por **limiar de XP** por trilha. A trilha *i* libera
  quando o **XP da trilha de progresso** (o XP total do usuário) atinge o limiar da trilha *i*.
  Limiares parametrizáveis em `app_settings` (ex.: curva por posição) ou por trilha curada.
- **Barra de progresso nas travadas:** cada trilha bloqueada exibe **barra XP atual / limiar** +
  "faltam X XP para liberar" (substitui o "🔒 Etapa X"). Dado de XP já existe (`user_progress.xp`,
  `XpService`); é sobretudo frontend + expor `xpAtual`/`xpNecessario`/`percent` no
  `TrilhaItem` (ex-`TrilhaItem`).
- **Cuidar:** o gate FREE/PREMIUM das trilhas curadas e overrides de disciplina (V48/V51) continuam
  valendo; o unlock por XP é ortogonal ao gate de plano. Copy: "Avance na trilha…" → ajustar p/ XP.
- **Complexidade:** o rename puxa MÉDIA (amplo, porém mecânico); a barra de XP é BAIXA.

---

### ✅ Fase PD-3 (core) — Seções de estudo + onboarding parametrizado — feito (2026-07-15, branch `feature/secoes-onboarding`) · PD-3.1 (jornada) adiada

Trilhas organizadas por **seção** (Vestibular, Concurso, ENEM, OAB, Residência, …), escolhida pelo
usuário no **primeiro login** e usada para filtrar/priorizar as trilhas.

- **[decisão] Reusar `exam_type`/área (sem entidade nova):** "seção" = agrupamento sobre o
  `exams.exam_type` já existente (família da prova). O onboarding grava a seção escolhida e as trilhas
  passam a filtrar/ordenar por ela. Migração mínima.
- **Onboarding:** estende o fluxo atual (V47 já coleta `preferred_exam_type` + `preferred_area` +
  `onboarding_completed`). Adicionar/oficializar o campo de **seção** (mapeável ao `preferred_exam_type`)
  e, se preciso, um catálogo de seções em `app_settings` para não hardcodar.
- **Trilha filtrada por seção:** `TrilhaService.getTrilhas` passa a considerar a seção do usuário
  (as questões/trilhas da seção primeiro; demais depois ou ocultas conforme regra a definir). Reaproveita
  a lógica de "área preferida primeiro" já existente (`SubjectArea`).
- **Decisões pendentes a fechar na fase:** lista canônica de seções do MVP; se seção **oculta** ou só
  **prioriza** trilhas de outras seções; relação seção × área (uma seção agrupa várias áreas/disciplinas).
- **[decidir] Reconciliar a trilha de progresso (dashboard) com as trilhas jogáveis (levantado 2026-07-15).**
  Hoje os dois não condizem: `trail_nodes` é uma **jornada temática fixa de 10 nós seedados** (Simulado
  Geral, História e Humanismo, Cálculo I, Biologia e Ecologia, Literatura e Artes, Revisão Final, …, todos
  `exam_type=ENEM`), enquanto a Trilha jogável são só as **4 áreas do ENEM** derivadas do `subject` das
  questões (Linguagens, Humanas, Natureza, Matemática). Não bate em **quantidade** (10 × 4), **nomes/
  granularidade** (nós como "Cálculo I"/"Química e Física" não têm trilha correspondente) nem em **vínculo**
  — a PD-2 desacoplou de vez (desbloqueio agora por XP, não pela posição no trail), então a jornada virou
  **puramente decorativa**. Direções a escolher: **(A)** gerar a trilha de progresso a partir das trilhas
  reais da seção (nós = trilhas jogáveis, clicáveis, na ordem de desbloqueio por XP) — passa a condizer de
  verdade; **(B)** manter a jornada como narrativa temática, mas **ligar cada nó à sua trilha** e cadastrar
  conteúdo para os temas hoje inexistentes. Se a jornada passar a ser **por seção** (PD-3), provavelmente
  deve refletir as trilhas reais daquela seção.
- **Complexidade:** MÉDIA — depende de quanto a Trilha (PD-2) já expõe de filtro.

---

### ✅ Fase PD-4 — Recompensas e presentes — feito (2026-07-15, branch `feature/recompensas-presentes`)

Calendário de recompensas por login + presente semanal. É a peça mais pesada (economia + reset por
período + concessão de simulado).

- **Recompensa diária por login:** calendário (ex.: 7 dias) que dá prêmio a cada login — moedas,
  XP, corações e, marcos maiores, itens especiais. Idempotente por dia (fuso BR), reaproveitando o
  ledger existente (`coin_transactions`) e o login diário já implementado.
- **Presente semanal = 1 simulado grátis:** ao completar a semana, concede **1 voucher de simulado**
  que **isenta o custo de 150 moedas** de um simulado do plano Free (Premium já é ilimitado — definir
  se recebe moedas/XP equivalentes no lugar). Voucher consumido no `AttemptService.startAttempt`
  (checar voucher antes de cobrar moedas).
- **Modelagem nova (provável):** `reward_calendars`/`user_reward_claims` (ou reaproveitar
  `challenges`/`user_challenges` da Fase 8) + `simulado_vouchers` (ou um saldo em `user_progress`).
  Parâmetros dos prêmios em `app_settings` (editor admin).
- **Reset por período:** job/cron ou cálculo lazy por data (padrão dos corações/desafios) para virar
  o ciclo diário e semanal no fuso BR.
- **UI:** modal/painel de calendário no Início (dia atual destacado, dias reclamados/travados);
  notificação de "presente disponível"; consumo do voucher visível na lista de simulados.
- **Admin:** parametrizar prêmios por dia e o presente semanal.
- **Complexidade:** ALTA — nova stack de recompensa + reset + voucher + UI; encostar na Fase 8
  (gamificação/economia) e no gate econômico do simulado.

---

### PD — Resumo de prioridade × complexidade

| Fase | Item do usuário | Prioridade | Complexidade | Depende de |
|------|-----------------|:---------:|:------------:|-----------|
| PD-1 | Nome "Sapiamente" | 1 | Baixa | — |
| PD-2 | Roleta→Trilha + barra de XP nas travadas | 2 | Média | PD-1 (copy) |
| PD-3 | Trilha por seção + onboarding | 3 | Média | PD-2 |
| PD-4 | Presentes (diário + simulado semanal) | 4 | Alta | Fase 8 (economia) |

> Todas são **pré-deploy** (antes da Fase 9). Migrations a partir de **V54** (última aplicada: V53).

---

## Onde Paramos

**v1.45.0 — Página inicial redesenhada + corações novos (2026-11-30, `feature/landing-redesign`):**
- **Landing (`/`) em tema claro gamificado:** header = o próprio `<app-topbar>` do sistema (visitante), com hover
  neon/preto só na landing; hero com **minijogo de 3 questões** (corações, ofensiva, pontos — só no navegador, sem
  API); **mapa "Seu caminho na Sapiamente"** (6 fases clicáveis + painel); Diferencial TRI, Blog, faixa final e
  Fale Conosco restilizados. Saíram contagem do ENEM, "Como funciona", pilares, depoimentos e o placar fictício.
  CTA principal → `/auth/register`. Estilos escopados (`_lp-base.scss`); fontes Lexend/JetBrains Mono só na home.
- **`AnimatedEmoji`** (`shared/components/animated-emoji`): Lottie por código de emoji ou `src`, carrega ao entrar
  na tela, `fallbackSrc` (baixa o JSON por `fetch` — o lottie-web não avisa falha de rede), `playing`, `restFrame`,
  `segment` (toca um trecho uma vez), quadro parado com reduced-motion, SSR-safe.
- **Corações:** ❤️ Noto animado (`red-heart.json`) no header, Trilha, Desafios, Planos, calendário de recompensas e
  Perfil; 💔 Noto (`broken-heart.json`: racha ~20, parte 40, despedaça 60–120, recompõe 140+) ao perder vida
  (trecho 0–110, overlay 1,5s→2s) e no modal "corações acabaram" (0–60); vidas perdidas = quadro 40 parado.
  `heart.json`/`heart-break.json` removidos. Emojis Noto = CC BY 4.0 (crédito no rodapé da landing).
- Testes: frontend **314 → 323**.

**v1.43.0 — Ids reais dos produtos do Google Play + configuração Google concluída (2026-11-24, branch `fix/play-product-ids`):**
- **V103:** os produtos de assinatura foram criados no Play Console como `premium_monthly`/`premium_annual`, mas a V100
  gravou `premium_mensal`/`premium_anual` em `plans.google_product_id`. Ids do Play não podem ser renomeados nem
  reaproveitados, então a V103 alinha o banco ao Play. O app lê os ids do `GET /api/plans` (sem ids fixos no código).
- **Configuração Google feita em produção:** conta de serviço `play-billing@simulados-plataform.iam.gserviceaccount.com`
  (Ver dados financeiros + Gerenciar pedidos e assinaturas), `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` (base64) e
  `GOOGLE_PLAY_RTDN_TOKEN` no `.env` da VPS, tópico Pub/Sub `play-billing` + push `play-billing-push` →
  `/api/billing/webhook/google?token=`, RTDN ligado no Play. Notificação de teste recebida (`event=google_play_rtdn_test`).
- **Falta:** teste de compra real com o app 1.0.20+22 (Loja ligada) na faixa de teste interno.
**v1.44.0 — Anúncios da Trilha e da Revisão + progresso do Nível ao reabrir a partida (2026-11-24, branch `feature/ads-trilha-revisao`):**
- **Trilha — 1º anúncio com atraso:** o intersticial do começo da partida saiu. O 1º anúncio vem após
  `ads.app.trilha_first_ad_after_questions` (5) questões OU `ads.app.trilha_first_ad_after_minutes` (3) minutos, o
  que vier primeiro; depois segue a cadência normal (`trilha_interstitial_every`/`_minutes`). A migration **V104**
  também desliga `ads.app.trilha_start_interstitial_enabled` (protege as versões antigas do app) e sobe o padrão de
  `ads.app.trilha_interstitial_minutes` de 3 para 5 (só se ainda estava em 3). O liga-desliga do anúncio de início
  saiu da tela Admin → Anúncios.
- **Revisar meus erros:** intersticial a cada `ads.app.review_interstitial_every` (5) questões revisadas (0 desliga;
  0 também com os intersticiais desligados) e bloco `ads.app.unit.review_interstitial` (vazio = usa o da Trilha).
  `GET /api/ads/config` ganhou `trilhaFirstAdAfterQuestions`, `trilhaFirstAdAfterMinutes`, `reviewInterstitialEvery`
  e `units.reviewInterstitial`.
- **Nível da Trilha ao reabrir:** o progresso por trilha sempre ficou salvo (`user_trilha_levels`), mas só vinha na
  resposta de cada questão — ao sair e voltar a barra sumia até a 1ª resposta e parecia ter zerado. A sessão
  (`POST /sessions` e `GET /sessions/active`) agora traz `trilhaProgress`; web e app mostram a barra já ao abrir.
- **App (branch `feature/app-mobile`, v1.0.19+21):** consome tudo acima + limpeza do estado da conta ao trocar de
  usuário (ver `mobile/PROGRESSO_MOBILE.md`). **Publicar o backend antes do app.**
- Migrations V101/V102 estão reservadas pelas branches `fix/seguranca-auditoria` e `feature/observabilidade-pais`.
  Testes: backend **862** · frontend **310**. Migration livre: **V105**.

**⚠️ SSG/Prerender para AdSense — TEMPORÁRIO, REVERTER após aprovação (2026-11-17, branch `feature/ssr-frontend`):**
O AdSense reprovava o site (`sapiamente.com`) por "conteúdo de pouca qualidade". Causa: SPA Angular servido
como assets estáticos → o HTML cru de toda página pública era um casco vazio (só `<title>`), conteúdo todo via
JS. **Correção:** habilitado **hybrid rendering do Angular 21 com `outputMode: "static"` (SSG/prerender)** só
nas rotas públicas ricas em texto — `/`, `/blog`, `/blog/:slug` (slugs lidos da API pública no build), `/termos`,
`/privacidade`, `/exclusao-conta`, `/fale-conosco`. O resto segue CSR. **Sem hidratação** (snapshot só p/ o
crawler; cliente re-renderiza). Deploy Cloudflare **inalterado** (output segue `dist/frontend/browser`; rotas de
app caem no fallback SPA). Arquivos novos: `main.server.ts`, `server-polyfills.ts` (shim de localStorage/
sessionStorage no Node), `app.config.server.ts`, `app.routes.server.ts`. Edições mínimas com `isPlatformBrowser`
(app.ts, theme.service, lottie-icon, blog-post) + `withFetch()` (app.config) + `server`/`outputMode` no
angular.json + deps `@angular/ssr`/`@angular/platform-server`. **Verificado:** `npm run build` → "Prerendered 12
static routes" com conteúdo real (landing ~5k chars, artigo ~8k chars visíveis, `index.csr.html` vazio); **310
testes verdes**. **DECISÃO DO DONO: após o AdSense APROVAR, REVERTER para a estrutura antiga (SPA puro).**
Passo a passo completo (o quê, por quê, como verificar e **checklist de reversão**) em **`docs/SSG_ADSENSE.md`**.
Obs.: o npm da máquina é 6.14.8 (corrompe o lockfile v3) — usar `corepack npm@11.11.0` para instalar/alterar deps.

**v1.37.0 — Segurança: Lote 2 da auditoria de 2026-11-02 (2026-11-02, branch `fix/seguranca-auditoria`):**
Itens A1, A3, A4 e A5 da `docs/AUDITORIA_SEGURANCA_2026-11-02.md`. Backend **884** / frontend **314** verdes; build de produção limpo.
- **A1 — Trilha (antifarm):** iniciar sessão e buscar questões exigem trilha liberada para o aluno (`assertTrilhaPlayable`, reusa `getTrilhas`: inexistente 404, Premium p/ Free 402, travada por XP 403). Responder exige questão da trilha, de prova PUBLISHED e não respondida no ciclo (antes, abrir sessão nova repetia a questão). "Recomeçar" limitado a **3/trilha/dia** (`gamification.roleta.max_restarts_per_day`, sem linha no admin). Power-ups de revelar/remover só em questão da trilha não respondida. Queries da Trilha filtram PUBLISHED. Desafio do Dia/Morte Súbita/Maratona já filtravam.
- **A3 — Gasto em dobro:** `@Version` em `user_progress` e `coupons` (migration **V101** — era V98, renumerada porque o Play Billing entrou antes com a V100); conflito concorrente → **409**. Teste de integração de dois débitos simultâneos.
- **A4 — MathJax/CSP:** MathJax fixado em 3.2.2 com SRI; config movida para `public/mathjax-config.js` (sem script inline); CSP completa em **Report-Only** no `_headers`, relatórios no Sentry. Aplicar a CSP após ~2 semanas sem violações legítimas.
- **A5 — Pipeline:** actions fixadas por SHA, `permissions: contents: read` no CI, `fingerprint` opcional no deploy (secret `VPS_HOST_FINGERPRINT`), IP da VPS e host do Neon removidos dos docs, seção de endurecimento da VPS no `DEPLOY_PRODUCAO.md`.
- **Atenção:** o Play Billing já entrou na main com a **V100** (v1.39.0); esta migration virou **V101**. Migration livre: **V103** (V102 = observabilidade-pais).

**v1.36.0 — Segurança: Lote 1 da auditoria de 2026-11-02 (2026-11-02, branch `fix/seguranca-auditoria`):**
Correções de maior retorno da `docs/AUDITORIA_SEGURANCA_2026-11-02.md` (Semana 1, exceto C3/anúncios).
- **C1 rate limit global:** `TRUSTED_PROXIES` aceita CIDR (`TrustedProxyMatcher`); compose com default
  `10.0.0.0/8,172.16.0.0/12,192.168.0.0/16`. Bucket chaveado pelo **padrão da regra** (variar o path não burla) +
  descarte de buckets ociosos. ⚠️ **Adicionar a linha `TRUSTED_PROXIES` no `docker-compose.yml` da VPS à mão.**
- **M5:** `GlobalExceptionHandler` mapeia 404/400/413/415/409/406 (antes viravam 500 + stack trace + Sentry).
- **401 × 403:** `RestSecurityErrorHandler` — token ausente/expirado → 401 JSON (o web só renova no 401); 403 só p/ permissão.
- **A2:** claim `typ` (access/refresh) no JWT; filtro só autentica `typ=access` (refresh não vale mais como Bearer);
  `/auth/refresh` recusa access token (refresh legado sem `typ` segue aceito). Troca de senha **revoga todas as
  sessões** e devolve um par novo (`ChangePasswordResponse`); o web guarda via `AuthService.replaceTokens`.
  Rollout: tokens de acesso antigos (sem `typ`) → 1 refresh automático por usuário.
- **M1:** "Sair" chama `POST /auth/logout` (revoga o refresh no servidor).
- **C2:** Trilha pública restrita a uma **vitrine fixa de 40 questões** publicadas; `/api/public/roleta/answer`
  só responde para elas (fim do oráculo de gabarito/extração do acervo).
- **M8:** tentativa nova só em prova `PUBLISHED` (ADMIN pode testar DRAFT); UUID inválido → 404.
- **Pendências:** app mobile precisa salvar os tokens devolvidos na troca de senha (senão desloga em até 1 h) e chamar
  `/auth/logout`; C3 (recompensas de anúncio sem SSV), A1/A3/A4/A5 = Lote 2.
- Testes: backend **872** verdes (novos: `TrustedProxyMatcherTest`, `JwtAuthenticationFilterTest`,
  `GlobalExceptionHandlerTest`, `SecurityErrorsIntegrationTest` + casos em RateLimit/Jwt/PublicRoleta/Attempt/Profile);
  frontend **314** verdes; build de produção limpo.
**v1.38.0 — País de acesso + linha do tempo do usuário no Grafana (2026-11-03, branch `feature/observabilidade-pais`):**
eventos de uso (`analytics_events.country`, migration **V102** — era V99, renumerada porque o Play Billing entrou antes com a V100) e logs do Loki (sufixo `| user=… country=…` via
`RequestLogContextFilter`) passam a carregar o país do cabeçalho `CF-IPCountry` (só o país, nunca o IP). Novo painel
Grafana "Sapiamente — Linha do tempo do usuário" (por e-mail: ações, países, atividade; + visão geral por país e
usuários mais ativos). Política de privacidade 1.3 cita o país aproximado, os registros de acesso e o IP no login.
⚠️ Mergear **depois** do PR #12 (V101); o JSON do painel precisa de `scp` para a VPS (o deploy não sincroniza
`observability/`). Play Billing passa a precisar de V100+.

**v1.35.0 — Medalha animada no card da Liga (2026-11-02):** o card "Liga semanal" do Início mostrava o emoji de
texto da divisão (o de Rubi aparecia como losango vermelho); agora usa a mesma medalha Lottie da página da Liga
(`leagueTierAsset` em `league.model.ts`, compartilhado entre `app-league` e `app-league-card`).

**v1.34.0 — Switch dos avisos no navegador (2026-11-02):** em Perfil → Configurações, "Avisos neste navegador"
virou o mesmo switch `.toggle` das outras preferências (antes eram botões Ativar/Desativar); desabilitado enquanto
processa ou quando o navegador bloqueou. Produção: chaves VAPID configuradas na VPS (`.env` + `docker-compose.yml`,
gerado em 2026-11-02, subject `https://sapiamente.com`), log `web_push_enabled` confirmado.

**v1.33.0 — Ícones como prêmio + dificuldade pela TRI + Ranking visível + datas de prova + Web Push (2026-11-02, `feature/avatares-premios`):**
- **Coleção de ícones:** 34 avatares SVG (4 iniciais liberados: sapo/coruja/gato/cachorro; 14 animais e 16 sazonais
  ganhos no prêmio diário). Catálogo no backend (`AvatarCatalog`/`AvatarSeason`), desbloqueios em `user_avatar_unlocks`
  (**V93**); `GET /api/users/me/avatars`; upload com `templateId` recusa ícone bloqueado (403). Perfil mostra
  liberados (com data em que ganhou), "para ganhar" e sazonais. Sazonal só se ganha na época e fica para sempre.
- **Prêmio diário por tipo de dia:** qua = ícone (sazonal na época) · qui = power-up · sex = coração (Free; Premium
  moedas) · o item substitui as moedas do dia (economia), com fallback para moedas. Animação de prêmio (presente
  tremendo/abrindo, raios, confete, cartões em sequência, moedas contando, "Usar agora" no ícone). Em dev,
  `?rewardDate=AAAA-MM-DD` simula o calendário (endpoints `/api/dev/rewards`, só perfil dev).
- **Dificuldade pela TRI:** terços por área pelo `b` do INEP (**V94** aplica no acervo; `QuestionDifficultyService`
  roda a cada import de TRI + botão no admin). Local: 21/313/36 → 125/122/123.
- **Ranking:** item no menu; página abre na Liga (`?aba=` para as dinâmicas); card "Liga semanal" no Início; o placar
  saiu da página Desafios (cada dinâmica tem "Ver ranking"). Metas: uma linha só (sem repetição).
- **Datas de prova:** `exam_events`/`user_exam_events` (**V95**, seed ENEM/FUVEST/Etec), admin "Datas de prova",
  popup ao entrar (contagem regressiva ou escolher), estado **por usuário no banco** (`exam_popup_state`, **V97**),
  "Minhas provas" no Perfil.
- **Web Push (navegador):** VAPID com criptografia RFC 8291/8292 só com JDK (sem lib), `web_push_subscriptions` +
  `notification_log` (dedup) + prefs `notify_hearts/daily_challenge/exams` (**V96**); lembretes Desafio do Dia 12h,
  ofensiva 19h, corações recarregados (Free) e prova chegando 9h. **Prod:** gerar par VAPID próprio e pôr
  `VAPID_*` no `.env` **e no docker-compose.yml da VPS à mão** (sem isso, envio é no-op).
- **Termos de Uso** reescritos (21 seções; menores, arrependimento, itens virtuais, fair play). Versão segue 1.0;
  faltam razão social/CNPJ/endereço/e-mail e alinhar a Política de Privacidade antes de subir para 1.1.
- Testes: backend **842** · frontend **308**. Migration livre: **V98** (o Play Billing deve virar V98+).

**v1.32.0 — Trilha: corações sem brecha + refazer trilha concluída (2026-11-02, `fix/trilha-coracoes-recomecar` + app `feature/app-mobile`):**
- **Sem corações = sem questão (servidor):** `RoletaService.submitAnswer` recusa com **402** quando o Free está com 0
  corações (antes só o cliente barrava — sair e reentrar na trilha liberava mais uma questão). Web: o "↺ Recomeçar"
  passou a checar `heartsBlocked` e o 402 abre o modal de corações mantendo a questão. App: ao entrar na trilha sem
  corações abre o modal (com vídeo) direto (`needsHearts`); 402 no submit também abre o modal em vez de pular a questão.
- **Refazer trilha concluída / Recomeçar:** migration **V92** (`roleta_sessions.cycle_start`). Uma sessão que abre
  **novo ciclo** faz o "% concluído" e as questões já respondidas contarem só a partir dela (queries
  `countDistinctQuestionsForUserAndTrilha`/`findAllAnsweredQuestionIdsForUserAndTrilha` com `NOT EXISTS` de ciclo mais
  novo). `startSession` abre ciclo novo quando a trilha já foi 100% respondida ou com `restart: true` (botão
  Recomeçar, web e app). Estatísticas/conquistas seguem com o histórico inteiro.
- **Blog:** verificado — 100% client-side (SPA estática no Cloudflare; backend só entrega Markdown via API + sitemap).
- Testes: backend **783** · frontend **287** · mobile analyze limpo. Migration livre: **V93** (Play Billing deve
  renumerar a V86 para V93+).

**v1.31.0 — Cadeados Lottie no status da medalha (2026-10-28, `feature/medalhas-lottie` + app 1.0.14+16):**
- O painel de hover da medalha (Perfil) trocou os emojis 🔒/🔓 por Lottie: `lock.json` (Bloqueado) e o novo
  **`lock-open.json`** (Desbloqueado), derivado do `lock.json` por `scripts/lottie/lock-open.mjs` (mesmo corpo,
  cores e balanço; alça erguida e girada) — rodar de novo se o `lock.json` mudar. No app, o detalhe da medalha
  usava o anel para "Desbloqueado" e passou a usar o mesmo cadeado aberto. `preview.mjs` aceita `--dir=`.

**v1.30.0 — Medalhas animadas em Lottie (2026-10-28, branch `feature/medalhas-lottie` + `feature/app-mobile`, deployado):**
- **As 25 conquistas do seed deixaram de ser emoji e viraram animações Lottie autorais** (sem libs/licença de
  terceiros), uma por `code`: `assets/lottie/medals/<code>.json`. Frame 0 = pose de repouso completa (medalha
  bloqueada congela nele, em cinza; o loop volta a ele).
- **Gerador em código:** `scripts/lottie/lib.mjs` (mini-DSL de formas/keyframes/morph/máscara) +
  `scripts/lottie/medals.mjs` (as 25 definições). `node scripts/lottie/medals.mjs [--mobile=<pasta mobile>]`
  regrava os JSON **e** a lista de códigos (`medal-codes.ts` no web, `lib/widgets/medal_codes.dart` no app).
  Para ajustar uma medalha, edite a definição e rode de novo — o JSON é artefato derivado.
  `scripts/lottie/preview.mjs` gera uma folha de contato (lottie-web no Edge headless) para revisar o desenho.
- **Web:** `<app-medal-icon [code] [icon] [size] [locked]>` (fallback: emoji do backend para conquistas sem
  animação) nos 6 pontos: grade de medalhas, conquistas recentes e painel de hover do Perfil; resumo da Trilha
  (conquista dinâmica mapeada p/ `precisao_95`/`genio`/`preciso_de_ajuda`); celebração de desbloqueio; cartão
  do placar. O anel `medal-ring` continua como moldura.
- **Backend:** `PlayerCardResponse.Ach` ganhou `code` (campo a mais, compatível) para o cartão do placar.
- **Mobile:** widget `MedalIcon` (mesmo fallback) no Perfil (grade, detalhe, recentes), overlay de celebração e
  cartão do placar; `pubspec.yaml` declara `assets/lottie/medals/`. Teste `test/medal_icon_test.dart` faz o parse
  das 25 com o player Flutter. ⚠️ Keyframes de **morph de caminho** usam tangentes escalares — o parser do
  `lottie` Flutter rejeita a forma em array que o lottie-web aceita.
- **Validação:** frontend 286 testes (+5) e build de produção OK; backend compila + ranking verde; mobile
  `flutter analyze` limpo + 3 testes; render conferido no lottie-web e no LottieDrawable do Flutter, tema claro
  e escuro.

**v1.29.0 — Ofensiva corrigida + calendário de recompensas corrido (2026-10-28, branch `fix/ofensiva-recompensas`):**
- **Ofensiva (2 bugs):** (1) usava `LocalDate.now()` sem fuso e o container roda em **UTC** → estudar depois das 21h
  (BR) caía no dia seguinte e o estudo da manhã seguinte não subia a ofensiva; agora `XpService.updateStreak`/
  `effectiveStreak` usam o fuso das configurações (`gamification.timezone`). (2) só contava ao **finalizar** sessão
  (Trilha/Simulado/Desafio do Dia); agora **responder qualquer questão** conta o dia — novo `StudyStreakService`
  chamado em Trilha, Simulado, Morte Súbita, Maratona e Revisar meus erros. `updateStreak` retorna se mudou (2ª
  chamada do dia não toca o banco). A ofensiva segue contando dias de **estudo**, não de login.
- **Recompensas corridas:** a tira é a semana do calendário (**Seg = dia 1 … Dom = dia 7**, prêmio do dia da semana;
  sexta = coração Free, domingo = voucher). Pular dia não reseta mais o ciclo (o voucher de domingo não exige 7 dias
  seguidos). Só se coleta o prêmio de hoje; dias passados: **coletado**, **"Recompensa não coletada"** (entrou e não
  coletou) ou **"Dia perdido"** (não entrou); antes do cadastro = neutro. Migration **V91** `user_activity_days`
  (dia de acesso × coleta, backfill do ledger `DAILY_LOGIN`, de `last_login_bonus_date` e do último acesso);
  `ActivityDayService` grava 1×/dia a partir do `JwtAuthenticationFilter`. Coleta com `UPDATE` condicional (clique
  duplo não paga 2×). `GET /api/rewards/calendar` ganhou `week[]` (`day/date/status`); campos antigos mantidos.
- **App** (branch `feature/app-mobile`, v1.0.12+14, commit `a658538`): lê `week` e mostra os mesmos estados.
- Testes: backend **775** verdes antes do rebase na v1.28.0; frontend **277**.

**v1.28.0 — Medição de navegação também no app (2026-10-27, `main` + app 1.0.11 na `feature/app-mobile`):**
- **App (Flutter, v1.0.11+13):** `features/analytics/analytics.dart` — consentimento próprio (aviso na tela inicial,
  "Aceitar"/"Agora não", + liga/desliga em Perfil → Configurações → Privacidade), guardado em `shared_preferences` (o
  armazenamento seguro é apagado no logout). Envia `app_open{version}`, abas (`/dashboard`, `/simulados`, `/trilha`,
  `/desafios`, `/perfil`) e telas, limites do Free (nota bloqueada, sem moedas, sem corações) e `simulado_exit`, em
  lote a cada 15 s ou ao ir para segundo plano, para o mesmo `POST /api/events` (plataforma `APP`). Loja do app fora.
- **Site:** Política de Privacidade **v1.2** cobre a medição no aplicativo; aviso do admin atualizado. Precisa estar no
  ar ANTES de publicar o app 1.0.11 na Play Store.
- Validado no emulador contra o backend local (aceitar → eventos `APP` ligados à conta; desligar → nenhum evento novo).

**v1.27.0 — Inteligência Camada 2: medição de navegação (2026-10-27, `main`):**
- **Eventos de uso** em `analytics_events` (migration **V90**; seed `analytics.retention_days`=365). `POST /api/events`
  público (token opcional, rate limit 30/min), lote de até 50, **catálogo fechado** (`AnalyticsEventCatalog`): `page_view`,
  `plans_viewed{from}`, `paywall_shown{reason}`, `checkout_started`, `checkout_returned`, `simulado_exit`, `app_open`.
  Usuário vem do token; texto livre e telas `/admin` descartados; plataforma por `ClientPlatform`.
- **Site:** `AnalyticsService` (Angular) só com **cookies de medição aceitos** (`ConsentService.measurementAllowed()`);
  rejeitar descarta a fila e o id anônimo. `?from=` em todos os CTAs de upgrade; paywalls (nota bloqueada, sem moedas,
  sem corações, trilha Premium); ida/volta do pagamento; saídas do simulado (pausa / ao trocar de tela). Lote a cada 15 s
  ou ao sair da página (`fetch keepalive`).
- **Admin:** Conversão Premium ganhou o funil "viu limite → planos → foi pagar → assinou", origem das visitas aos planos
  e efeito de cada paywall (com achados na leitura guiada); Onde os alunos erram ganhou "Saídas do simulado". Visitante
  que se cadastra depois é ligado à conta pelo id anônimo.
- **LGPD:** Política de Privacidade v1.1 (medição, finalidade, retenção de 12 meses); link do banner de cookies corrigido
  para `/privacidade`. `AnalyticsRetentionJob` apaga eventos > `analytics.retention_days` (mín. 30).
- **Pendente:** app mobile ainda não envia eventos (precisa decidir o consentimento no app). Migration livre: **V91**
  (o Play Billing precisa renumerar a V86 para V91+ antes do merge).
- Testes: backend **765 → 769**; frontend **277 → 281**; build limpo. Validado E2E local (navegador real → evento no banco
  → painel de conversão).

**v1.26.0 — Área "Inteligência" no admin: onde os alunos erram e conversão Premium (2026-10-27, `main`):**
- **Camada 1 da análise de alunos** (só dados existentes, sem rastreamento novo). Novo grupo **Inteligência** na navegação
  do admin com 2 páginas, cada uma abrindo com uma **Leitura guiada** (achados escritos em frases para decisão):
  - **Onde os alunos erram** (`/admin/dificuldades`, `GET /api/admin/insights/difficulties`): acerto por disciplina
    (fácil/média/difícil, tempo certo×errado, **chute rápido** = erro < 20 s no simulado), **questões que mais derrubam**
    com a alternativa errada mais marcada (distribuição por alternativa + "Abrir para corrigir" → revisão da prova
    `?question=`), contagem de **pegadinhas/gabarito a conferir** (errada mais marcada que a certa) e **dificuldade
    cadastrada desalinhada** (Fácil < 50%, Difícil > 70%, Média < 25% ou > 90%). Filtros: período, simulado/Trilha,
    tipo de prova, mínimo de respostas.
  - **Conversão Premium** (`/admin/conversao`, `GET /api/admin/insights/conversion`): jornada do cadastro ao pagamento,
    quem paga × quem não paga (1ª semana), limites do Free (nota bloqueada, simulado com moedas, sem corações, vídeo
    premiado, compra de moedas) com a conversão de cada grupo, conversão por origem/plataforma/foco e os **Free mais
    ativos** (30 dias). "Pagou" = assinatura paga não-cortesia (`provider <> 'ADMIN'`); contas ADMIN fora de tudo.
- **Backend:** `InsightsQueries` (SQL nativo, `NamedParameterJdbcTemplate`, somente leitura), `AdminInsightsService`
  (rankings/funil/achados, testado sem banco), `AdminInsightsController`, `AdminInsightsDtos`. **Sem migration.**
- **Pontos cegos (Camada 2, não feita):** checkout iniciado/abandonado (o checkout não grava nada antes do pagamento),
  telas vistas, travas de moedas no início do simulado. Próximo passo: tabela própria `analytics_events` (web + app).
- Testes: backend **759 → 765** (`AdminInsightsServiceTest`, 6); frontend **277**; build limpo. Migration livre: **V90**.

**v1.24.0 — Seção "Usando a Sapiamente", ícones Lottie autorais e ajustes de UI (2026-10-27, `main`):**
- **Blog:** categoria nova `plataforma` ("Usando a Sapiamente") em `BlogCategory` + `BLOG_CATEGORIES` (capa violeta) e
  2 artigos em `docs/blog/posts/` (`como-usar-a-sapiamente`, `como-calculamos-a-nota-tri` — este com a fórmula 3PL e o
  significado dos selos calibrado/estimativa/misto/baixa precisão). **Importar em produção pelo admin** (sem seed).
- **Ícones Lottie autorais** (substituem emojis), gerados por `scripts/lottie/gerar_icones.py`: presente (header,
  calendário, simulados), dardo (Desafios/Metas/Trilha/landing), aceno (Início/onboarding), máscaras (avatar), envelope
  (resumo por e-mail), lua, sol, cronômetro (Configurações), cadeado (nota Premium) e as **6 medalhas das divisões da
  Liga** (`league-*.json`). Fogo das ofensivas → `flame.json`; troféu/relógio/moeda/doc/estrela/raio nos Desafios.
  `LottieIconComponent` ganhou `restFrame` (quadro de descanso parado/reduced-motion).
- **Fixes:** alto contraste + escuro deixava `--paper-2` claro (abas do Perfil/Blog brancas) → redefinido em
  `html.high-contrast.dark`; **landing no celular sem menu** (nav sumia ≤920px sem substituto e "Criar conta" cortava)
  → hambúrguer com o menu completo, "Entrar" vai para o menu ≤520px.
- **UI:** Perfil → Configurações em grade 2×2 com cards da mesma altura e botões no rodapé (controle desce de linha
  quando não cabe); buscas de Simulados e Blog recolhidas, abrindo em 0,5s no hover/foco (abertas com texto).
- **Testes:** backend 759 / frontend 277 verdes; build ok. Verificado por capturas (CDP com API mockada no navegador).

**v1.22.0–v1.23.0 — Blog público da Sapiamente (2026-10-27, `main`):**
- **Acesso:** blog **público** (sem `authGuard`). Rotas `/blog` (listagem, estado na URL `?categoria=&q=&page=`) e
  `/blog/:slug` (artigo) como filhas **abertas** do `MainLayout` — visitante lê sem login; logado lê dentro do layout
  (topbar/chips). Item **"Blog"** na topbar (visitante: entre Ranking e Planos; logado: antes de Perfil), no header e
  rodapé da landing, e seção **"Do blog"** na landing (3 mais recentes, antes do CTA final — **some com zero posts**).
- **Header:** a pílula central não encolhe nem rola; vira hambúrguer em **≤1000px (visitante)** / **≤1180px (logado)**
  (antes ≤880px), e o menu fecha em qualquer navegação (`NavigationEnd`).
- **Backend:** módulo `modules/blog` (`BlogPost`, `BlogCategory`, `BlogText`, `BlogService`, `PublicBlogController`) +
  admin (`AdminBlogController/Service/Dtos`). Migration **V89** `blog_posts` (**sem seed**). ⚠️ **O Play Billing (V86 na branch) agora entra
  como V90** — a V88 fica sem uso; com a V89 já em produção, uma V88 depois dela derrubaria o boot (sem out-of-order). API pública `/api/public/blog/posts`, `/posts/{slug}`, `/posts/{slug}/related`, `/sitemap.xml`; busca
  acento/caixa-insensível via coluna `search_text` mantida pela aplicação (sem depender de `unaccent`); rate limit
  60/min por path. Admin: CRUD + publicar/despublicar/agendar + capa no R2 (`blog/<uuid>.<ext>`, magic bytes).
- **Frontend:** `modules/blog` (lista, artigo, card reutilizável, `blog-markdown.ts` — renderer **seguro por construção**,
  escapa todo o texto do autor; usado no artigo E na pré-visualização do admin). Artigo: capa 21:9, sumário "Neste
  artigo" (≥2 h2), tags, compartilhar, CTA (visitante: cadastro + `/trilha-demo`; logado: `/trilha`), relacionados,
  SEO por post (title/description/canonical/OG + JSON-LD `BlogPosting`, removido ao sair; 404 → `noindex`). Anúncio
  só Free **e** cookies aceitos (`ConsentService`), abaixo do grid e no rodapé do artigo (slots `blogLista`/`blogArtigo`
  vazios em `ad-slots.ts`). Página admin **Conteúdo → Blog** (editor Markdown com pré-visualização lado a lado).
- **Tokens novos:** `--r-xl` (36px; editorial 20 / aqua 40) e `--prose-link/-code-bg/-quote-bg/-quote-bar` com
  variantes dark e alto contraste; estilo do corpo em `styles/_blog-prose.scss` (global, serve público e admin).
- **SEO:** `robots.txt` com `Allow: /blog` + sitemap do backend (`api.sapiamente.com/api/public/blog/sitemap.xml`);
  `/blog` no `sitemap.xml` estático. **TODO:** prerender das rotas do blog (SPA sem SSR → preview social genérico
  para quem não executa JS; o Google renderiza JS).
- **Testes:** backend **758** verdes (+29: `BlogServiceTest`, `AdminBlogServiceTest`, `BlogPublicApiIntegrationTest` no
  H2 com MockMvc); frontend **270** verdes (+9 `blog-markdown.spec`); build de produção ok.
- **Não validado:** as telas não foram abertas num navegador (sem ferramenta de navegador na sessão) e a V89 não foi
  aplicada no Postgres local (para não quebrar a ordem das migrations do branch do Play Billing).
- **v1.23.0 — conteúdo e ferramentas:** 4 guias versionados em `docs/blog/posts/` (ENEM 2026, Vestibulinho Etec 2027,
  Fuvest 2027, 5 métodos de estudo — fatos conferidos em fontes oficiais/imprensa em 27/10/2026) com capas SVG em
  `frontend/src/assets/blog/`. Renderer ganhou **tabelas GFM**, **caixas de destaque** (`[!DICA]`/`[!ATENCAO]`/`[!INFO]`/
  `[!RESUMO]`), **cartões de datas** (```` ```datas ````), **gráfico de barras** (```` ```barras ````, largura por classe) e
  listas numeradas como passos; fix de negrito com itálico dentro e dos marcadores de lista (preflight do Tailwind).
  Página do artigo numa coluna única de 960px (texto 19px). Admin: **Importar .md** (preenche o editor a partir do
  front matter; slug existente → atualiza) + campo de URL da capa. Script `scripts/blog/importar-posts.mjs`
  (cria/atualiza por slug via API admin; `--dry-run`, `--only`). Skill **`blog-materia`** (`.claude/skills/`): notícia →
  matéria verificada no padrão do blog + capa (`gerar-capa.mjs`) + `.md` pronto para importar.
- **Produção:** os 4 guias **não** são publicados pelo deploy (não há seed) — importar pelo admin de produção.
- **Futuro:** blog no app mobile (Flutter).

**v1.20.0 — Anúncios do app: início da Trilha, pausa do simulado, power-up e corações por vídeo (2026-10-22, `main`):**
- **Contexto:** a v1.0.8 do app (AdMob real) fechava ao abrir — R8 removia o `WorkDatabase_Impl` do WorkManager
  (trazido pelo AdMob); corrigido no app com regras de keep (`feature/app-mobile`). Corrigido o crash, só o anúncio
  de abrir o simulado aparecia: pausar não tinha anúncio, a Trilha por tempo dependia de um premiado já carregado
  (bloco novo sem fill → nada) e não havia anúncio no início da Trilha, ao usar power-up nem para corações.
- **Backend:** `GET/POST /api/ads/reward/hearts` — Free ganha **5 corações** (`ads.reward.hearts_amount`) assistindo
  um vídeo quando acabam; o 1º é liberado na hora e os seguintes só após **5 min** do último
  (`ads.reward.hearts_cooldown_minutes`); 400 se Premium, se ainda tem todos os corações ou dentro do intervalo.
  Usa a mesma concessão da compra (`HeartsService.addPurchased`) — a recarga por tempo não muda. Eventos `HEARTS`
  em `ad_reward_events`; rate limit 6/min. `GET /api/ads/config` ganhou `trilhaStartInterstitial`,
  `simuladoPauseInterstitial`, `powerUpUseRewarded`, `heartsRewarded`, `heartsRewardAmount`, `heartsCooldownMinutes`
  e os blocos `trilhaStartInterstitial`/`powerUpUseRewarded`/`heartsRewarded` (vazios → reaproveitam um bloco do
  mesmo formato).
- **Migration V87** (seed das chaves em `app_settings`) + **Admin → Anúncios** com os liga-desliga, números e blocos
  novos. Numerada V87 porque a V86 é do Play Billing (ainda não mergeado) — **renumerar a do Play Billing para V90** (a V89 virou do blog)
  antes de mergear (sem out-of-order, uma V86 depois da V87 derruba o boot).
- **App (`feature/app-mobile`, v1.0.9+11):** consome tudo acima; `.aab` para a Play Store gerado por quem tem a chave.
- **Testes:** backend **729** (AdsService 21, 8 novos). Validado no emulador (backend local) e no celular (produção).

**v1.15.0 — Liga mostra todos os jogadores, agrupados por divisão (2026-10-13, `main`):**
- **Antes:** a aba Liga mostrava só a sala do usuário (mesma divisão). Com poucos usuários ativos espalhados por 6
  divisões, quem estava sozinho numa divisão via só a si mesmo (ex.: admin no Diamante com 2 pessoas, outra conta
  sozinha na Safira).
- **Agora:** `GET /api/league/me` lista **todos** os jogadores da semana (teto 200 + o próprio usuário), ordenados por
  divisão (Diamante primeiro) e XP; `Entry` ganhou `tierIndex`/`tierName`/`tierEmoji` e o `rank` passou a ser a posição
  **dentro da divisão**. A zona (↑ sobe / ↓ desce) continua calculada **na sala** de cada jogador; `myRank` = posição na
  sala; `closeWeek` intocado. Front: cabeçalho por divisão (a do usuário em destaque) + seta de zona por linha (saíram os
  divisores "zona de promoção/rebaixamento").
- **Mobile:** o app consome o mesmo endpoint — ajuste na branch `feature/app-mobile` (precisa de nova versão do app).

**v1.13.0 — Observabilidade no ar em produção + Cadastro/Último acesso no admin (2026-10-13, `main`):**
- **Stack de observabilidade em produção (VPS):** projeto Compose separado `answer-obs`
  (`docker-compose.observability.prod.yml` + `observability/prod/`) na rede `answer_edge` — Prometheus (scrape interno
  `backend:8080`, 15d/2GB), Blackbox (sondas nas URLs públicas), Loki (7d, compactor), Alertmanager e Grafana (só
  `127.0.0.1:3001`, acesso via túnel SSH). Nada exposto à internet; `/actuator/prometheus` segue bloqueado na Cloudflare.
  Backend com `PROMETHEUS_URL`/`LOKI_URL` → acende gráfico e logs do Dashboard admin. Doc: `docs/OBSERVABILIDADE.md` §8.
- **Fix loki4j 2.x:** `logback-spring.xml` usava a sintaxe 1.x (`<format><label>`), ignorada em silêncio pela 2.0.3 —
  logs chegavam com `app=default` e o dashboard ficava vazio. Agora `<labels>application=platform-backend</labels>`.
- **Admin → Usuários:** colunas **Cadastro** (`users.created_at`) e **Último acesso** (`user_platform_access.last_seen_at`,
  com tempo relativo). `UserAdminResponse.createdAt` novo.
- **Alertas por e-mail ligados (v1.14.0):** `observability/prod/alertmanager.yml` com receiver Brevo SMTP →
  primaldevsdevs@gmail.com (remetente `no-reply@sapiamente.com`); `smtp_password` na VPS com dono uid 65534
  (usuário do container). Teste enviado sem falhas.
- **Monitor externo:** UptimeRobot (grátis, conta do usuário) — "Sapiamente API" (keyword `UP` em
  `/actuator/health`) + "Sapiamente Site", a cada 5 min, alerta por e-mail. Cobre a VPS inteira fora do ar.

**v1.0.0 — marco estável + questão anulada no admin (2026-10-02, branch `feature/ajustes-gerais`):**
- **Versionamento:** a série passa a ser **1.x.x** (cada commit incrementa o *minor*; *major* só por decisão explícita). Versão em `backend/pom.xml`, `frontend/package.json` e `README.md`.
- **Questão anulada:** `AdminProvaService.updateQuestion` e `saveQuestion` (front, revisão de prova) deixaram de exigir alternativa correta — questão sem gabarito pode ser salva. Escolha única com >1 correta continua rejeitada. Obs.: no simulado, questão sem correta conta como erro para o aluno (tratamento neutro de anulada não implementado).
- **Mobile (branch `feature/mobile-ajustes-gerais`, worktree `answer-mobile`, não mergeada):** `allowBackup=false` + `data_extraction_rules` e `TokenStorage` tolerante a leitura ilegível (corrige precisar limpar dados após reinstalar); `MathText` reescreve `\operatorname{x}` (o flutter_math_fork falhava com `\left`/`\!` em seguida → LaTeX cru).

**Ofuscação AES-GCM de Trilha/Simulado/Desafios + lição sobre `docker-compose.yml` da VPS não ser sincronizado pelo deploy (2026-10-02, `main` v0.108.0):**

Pedido do usuário: o enunciado/alternativas de Trilha, Simulado e Desafios apareciam em texto plano na
aba Network do navegador, facilitando extração trivial do conteúdo das provas. Implementada ofuscação
(não é sigilo real — a chave roda no bundle JS do navegador de qualquer forma).

- **`PayloadEncryptionService`** (`shared/security`) cifra o corpo da resposta com **AES-256-GCM** (chave
  derivada via SHA-256 de uma passphrase compartilhada, IV aleatório por chamada). `@EncryptedResponse` +
  `EncryptedResponseBodyAdvice` aplicam a cifra nos métodos de controller anotados, trocando o DTO normal
  por um envelope `{enc,iv,data}` antes de serializar.
- **Endpoints marcados:** `GET /api/roleta/trilhas/{id}/questoes`, `GET /api/public/roleta/questions`,
  `GET /api/attempts/{id}/questions/{n}`, `GET /api/daily-challenge`(+`/review`),
  `POST /api/survival/start|answer`, `POST /api/marathon/start|answer`.
- **Achado durante a implementação:** o app mobile (Flutter, branch `feature/app-mobile`, com APKs de
  teste já em circulação) consome os MESMOS endpoints e não teria como decifrar. Resolvido com
  **negociação por header** — o backend só cifra quando a requisição traz
  `X-Accepts-Encrypted-Payload: aes-gcm` (enviado só pelo interceptor novo do frontend web,
  `payload-decryption.interceptor.ts`). Sem o header, a resposta sai em texto plano como sempre: mobile,
  Swagger "Try it out", Postman e qualquer outro cliente continuam funcionando sem quebrar.
- **Chave de produção:** `PAYLOAD_ENCRYPTION_KEY` (backend, `.env`) precisa ser IDÊNTICA a
  `payloadEncryptionKey` em `frontend/src/environments/environment.prod.ts` — documentado em
  `.env.example`/`.env.prod.example`.

**🚨 Incidente em produção + lição aprendida (mesma entrega):** o primeiro deploy saiu com o backend
usando a chave **default de dev** em vez da chave de produção — `environment.prod.ts` e o backend ficaram
com chaves diferentes, e a decriptação falhava para todo mundo no site (Trilha/Simulado/Desafios
quebrados). Causa raiz: **o workflow `deploy.yml` só faz `docker compose pull backend && up` na VPS — ele
NUNCA sincroniza o `docker-compose.yml` do repositório para lá.** O `docker-compose.yml` da VPS é um
arquivo à parte, mantido manualmente, e **já estava desatualizado em várias env vars** (nem o
`TURNSTILE_SECRET`, adicionado bem antes, tinha chegado lá). Então adicionar uma env var nova no
`docker-compose.yml` do repo **não tem efeito nenhum em produção** até alguém editar o arquivo na VPS à
mão e rodar `docker compose up -d backend` de novo.

> **Regra para a próxima vez que uma env var nova entrar no projeto:** editar `docker-compose.yml` no
> repo é só metade do trabalho. A outra metade é SSH na VPS (`/root/answer/docker-compose.yml`), adicionar
> a mesma linha lá (`NOME_DA_VAR: ${NOME_DA_VAR}` dentro do bloco `environment:` do serviço `backend`) e
> `docker compose up -d backend` — **antes ou junto** do deploy que depende dela, nunca depois assumindo
> que "vai sincronizar sozinho". Validar com um round-trip real (não só o healthcheck) quando a mudança
> envolver uma chave/segredo que precisa bater entre dois lados (ex.: uma chave de cifra compartilhada
> entre frontend e backend) — foi só testando a decriptação de verdade contra a resposta real da API que o
> descompasso apareceu; o `/actuator/health` 200 não detectaria esse tipo de erro.
- **Validação:** testes novos (`PayloadEncryptionServiceTest`, `EncryptedResponseBodyAdviceTest`,
  `payload-decryption.interceptor.spec.ts`) + suítes completas sem regressão (backend verde, frontend
  **240** verdes); build de produção do frontend limpo. Round-trip real conferido em produção após o fix:
  Java cifra → decifra com Node `crypto` puro (sem reusar código do projeto) → bate com a chave de
  `environment.prod.ts`; sem o header, continua vindo em JSON plano (mobile/Swagger protegidos).

---

**Reversão do conteúdo aberto sem login (2026-10-02, `main`, commit `112e2ed`):**

A pedido do usuário, a feature v0.108.0 anterior ("Trilha/Simulados/Planos/Ranking/Dashboard/Desafios
acessíveis sem login", ver entrada de 2026-09-28 abaixo) foi **revertida** da `main` via
`git revert 8a9ce43` — motivo não detalhado na conversa. O código foi preservado na branch
**`feature/conteudo-aberto-sem-login`** (aponta pro commit original `8a9ce43`), caso precise ser
reaplicado no futuro. Revert limpo, sem conflitos; versões/README voltaram a `0.107.0` automaticamente
(o próprio commit revertido tinha feito o bump). Validado antes do push: backend e frontend de volta à
baseline anterior (237 testes frontend). Depois do deploy, confirmado em produção que `GET /api/exams` e
`GET /api/ranking/{board}` voltaram a exigir login (403 sem token).

---

**Trilha não vazava mais o banco de questões inteiro + cor da barra do navegador mobile corrigida (2026-09-15, `main` v0.106.0):**

Duas correções pontuais pedidas em auditoria de segurança/UX pontual (sem branch dedicada — commit direto
na `main`, seguindo o padrão recente do repositório). Backend **644 → 646** verdes, frontend **237** verdes
(módulo Roleta 12/12), build de produção do frontend limpo.

- **Extração em massa do banco de questões pela Trilha (achado de segurança, corrigido):**
  `GET /api/roleta/trilhas/{id}/questoes` devolvia **todas** as questões (enunciado + alternativas) de uma
  disciplina inteira — ou, na Trilha Infinita, de um tipo de prova inteiro (ex.: todo o acervo ENEM) — numa
  única resposta JSON, sem paginação nem limite. Bastava abrir o painel de rede do navegador ao entrar em
  qualquer trilha para extrair o conteúdo curado inteiro daquele assunto (sem gabarito exposto, mas com todo
  o texto). Sem rate limit na rota. Investigação comparou com as demais superfícies que servem questões:
  Simulados (`AttemptService.getQuestion`), Desafio Diário/Morte Súbita/Maratona e "Revisar meus erros" já
  estavam corretamente protegidos (gabarito liberado só server-side após FINISHED; questões servidas uma a
  uma ou em lote pequeno/paginado) — só a Trilha tinha o problema.
  - **Fix:** `RoletaService.getQuestionsForTrilha` agora embaralha e corta a resposta em lotes de no máximo
    **`QUESTIONS_BATCH_SIZE` = 40** questões, com novo parâmetro `excludeIds` (o cliente informa o que já
    obteve/respondeu, o servidor nunca repete). `RoletaController` expõe `excludeIds` como query param.
    `RateLimitFilter` ganhou regra para `GET /api/roleta/trilhas/*/questoes` (20/min).
  - **Frontend:** `roleta.service.ts#getQuestions` aceita `excludeIds`; `roleta.component.ts` passa as
    questões já usadas ao entrar na trilha e, quando o lote local se esgota numa sessão longa, busca um
    **novo lote** (excluindo o que já viu) em vez de encerrar a sessão cedo — o aluno não percebe diferença
    na experiência de jogo contínuo.
  - **Trade-off registrado:** com amostragem aleatória de 40, disciplinas com poucas questões de uma
    dificuldade rara podem cair com mais frequência no fallback "qualquer questão não usada" do algoritmo
    de dificuldade adaptativa — não é bug, é o preço de nunca expor o acervo inteiro de uma vez.
  - **Testes novos:** `RoletaServiceTest` (+2: lote nunca excede 40; `excludeIds` não repete) e
    `roleta.service.spec.ts` (+1: `excludeIds` vai como query param).
- **Barra do navegador mobile (Chrome/Android) ficava azul, não verde (fix de UX):** `frontend/src/index.html`
  tinha `<meta name="theme-color" content="#12B5EA">` — o azul `--primary` do **design system antigo**
  (`DESIGN_SYSTEM.md`), nunca atualizado desde o redesign "Energetic Premium" (2026-06-12). Trocado para
  `#0FB7A6` (`--teal`, cor de marca do design system atual). Não havia `manifest.json`/webmanifest com
  `theme_color` próprio — a meta tag era a única fonte.

---

**Nota ofuscada (paywall Free), formato de tempo, e-mail de evolução e fixes de mobile (2026-09-14, `main` v0.103.0→v0.105.0 + branch `feature/app-mobile`):**

Pacote de 5 entregas pedidas numa rodada de ajustes pré-lançamento (loja/ads/conta de menores ficaram só
como pesquisa/descoberta, ver abaixo — nada implementado ainda nesses três). Backend **639 → 642** verdes,
frontend **236** verdes, mobile `flutter analyze` limpo + build debug OK em cada etapa.

- **Nota ofuscada no plano Free (v0.103.0 + v0.105.0):** ao concluir o simulado, o aluno Free vê a nota
  borrada (percentual, acertos, nota TRI por área, faixa ENEM, % por matéria) com CTA "Assine Premium para
  ver sua nota completa" → `/planos`; Premium sempre vê tudo. Primeira leva (v0.103.0) só borrou no
  **cliente** (CSS `filter:blur`) — o JSON do backend continuava com a nota completa, visível via
  inspeção de rede. **Fechado em v0.105.0:** `GET /api/attempts/{id}/result` (card "Sua nota" da revisão) e
  `GET /api/attempts` (lista "Concluídos") passaram a **zerar de verdade** percentual/acertos/TRI/faixa
  ENEM/desempenho por matéria pro Free, com um novo campo `locked` sinalizando a ofuscação (total de
  questões, tempo e XP continuam, não são sensíveis). **Decisão consciente:** a resposta do `finish()` (tela
  de resultado logo após terminar) continua com o dado real, borrado só no cliente — ali o aluno acabou de
  fazer a prova ele mesmo, e mudar isso quebraria a animação do anel/troféu; o risco real é alguém
  reconsultando a nota depois indefinidamente, que é o que os dois GETs agora bloqueiam. Frontend e mobile
  trocam o `0%`/`0 acertos` que a ofuscação no servidor geraria por um selo de cadeado + CTA (no app, sem
  link de compra — v1 sem IAP, ver decisão da Fase Mobile).
- **Formato de tempo (preferência do aluno) — nova preferência `timeFormat` (MINUTES|HOURS_MINUTES),
  migration V76:** toggle em Perfil → Configurações → Aparência (persiste na hora, como o modo escuro).
  Aplicado ao cronômetro e aos chips de tempo (total/médio por questão) no simulado, web e mobile
  (`timeFormatProvider`, sincronizado do servidor ao abrir o app no `MainShell`).
- **E-mail de evolução (v0.104.0) — nova preferência `digestFrequency` (WEEKLY|MONTHLY), migration V77:**
  seletor em Perfil → Notificações (só aparece com "Simulados" ligado, reaproveitado como opt-out geral).
  `ProgressDigestService` (`modules/digest`) manda o resumo (simulados concluídos, % de acerto médio, tempo
  estudado) só pra quem estudou no período; `ProgressDigestJob` dispara toda segunda 8h (semanal) e todo
  dia 1 do mês 8h (mensal), fuso BR. `EmailProvider.sendProgressDigest` implementado no Brevo e no Mock.
  Nunca disparou de verdade em produção ainda (só testado via suíte automatizada).
- **Fix: botões sobre a barra de navegação do Android (mobile):** o mesmo bug já corrigido uma vez em
  `exam_runner_screen.dart` (`MediaQuery.padding.bottom` sem piso mínimo) reapareceu em mais 3 telas —
  revisão do simulado, modal "acabaram as vidas" e "Revisar meus erros". Trocado por
  `SafeArea(top:false, minimum:...)` nas três. Não foi uma varredura manual tela a tela — só as encontradas
  pelo padrão de busca conhecido; pode haver outras com uma causa diferente.
- **Descobertas registradas (sem código novo):**
  - **AdSense (web) já estava implementado e mergeado** (v0.95.0, antes desta sessão) — publisher id
    configurado, `ads.txt`, meta tag, `<app-ad-slot>` com gate por plano. Só falta **ação sua no painel**:
    aprovar a conta e criar os ad units (os `slot=""` ficam vazios até você colar os `data-ad-slot`). Ver
    `docs/ADSENSE.md`.
  - **Loja e ads no app mobile estão desligados de propósito** (`kStoreEnabled`/`kAdsEnabled = false` em
    `mobile/lib/core/config/features.dart`) pra não reprovar na Play Store — conteúdo digital vendido no
    app exige Google Play Billing (Asaas direto não serve) e o slot de ads hoje é só placeholder. Ativar
    de verdade exige integrar Play Billing (loja) e o SDK do AdMob (ads) — nenhum dos dois foi iniciado.
  - **Conta de responsável para menores (Lei 15.211/2025 — ECA Digital/Lei Felca):** pesquisa de
    fornecedor de verificação de CPF/idade feita (recomendação: `entrar.api.br` pro MVP — R$0,02/consulta,
    self-service, valida contra a Receita; Serpro como opção mais "oficial" pra quando escalar; vale cotar
    a FonteData, especializada nessa lei). **Nenhuma implementação começou** (fluxo Master+Dependente,
    schema novo, telas, etc.).
- **Verificação em produção:** `main` empurrado 3× hoje (v0.103.0, v0.104.0, v0.105.0); `/actuator/health`
  confirmado 200 depois de cada push, mas **sem confirmação direta** de que as migrations V76/V77 rodaram
  ou que o job do e-mail registrou (sem acesso a logs/banco da VPS nesta sessão).
- **Mobile:** commitado em `feature/app-mobile` (não mergeada — merge dispara deploy de produção do
  backend). Nenhuma dessas mudanças chegou a um build publicado na Play Store ainda.
- Migration livre: **V78**.

**SEO do site (2026-08-21, branch `feature/ajuste-gerais_gamificacao_trilha1_seo`, v0.91.0):**

Otimização de SEO do frontend (sem SSR — foco na landing pública, a página indexável principal).
- **`index.html` enriquecido:** `lang="pt-BR"`, `<title>` descritivo, **meta description**, keywords, author,
  `robots`, `theme-color`, **canonical**, **Open Graph** completo + **Twitter Card** (`summary_large_image`),
  **JSON-LD** (`Organization` + `WebSite` + `SoftwareApplication` educacional/grátis) e `preconnect` para
  `api.`/`cdn.sapiamente.com`. OG image = mascote 512×512 (recomendado trocar por 1200×630 dedicada).
- **`public/robots.txt`:** permite público, bloqueia áreas logadas (dashboard/perfil/planos/desafios/ranking/
  revisar/simulados/trilha/auth) e aponta o sitemap. **Não cita `/admin`** de propósito (não revelar o caminho).
- **`public/sitemap.xml`:** `/`, `/trilha-demo`, `/auth/register`, `/auth/login`, `/fale-conosco`, `/termos`.
- **`SeoTitleStrategy`** (`core/seo/`, provido no `app.config.ts`): a cada navegação atualiza `<title>`
  (sufixo da marca), **description**, **canonical** e **OG/Twitter** por rota, lendo `description`/`robots`
  de `route.data`. Rotas públicas ganharam descrições; área logada e `/admin` ficam **`noindex`**.
- **Validação:** build de produção do frontend limpo (`robots.txt`/`sitemap.xml` no output + `index.html` com
  lang/canonical/OG/JSON-LD); **frontend 232** testes verdes.
- **Próximos passos (fora do código):** verificar o domínio no **Google Search Console** + enviar o sitemap
  (idem Bing); gerar **OG image 1200×630**; **prerender/SSR** da landing se quiser preview social perfeito por
  rota (esforço maior).

**Power-ups na Trilha + Nível da Trilha + catálogo parametrizável no admin + questionCode do JSON na revisão (2026-08-21, branch `feature/ajuste-gerais_gamificacao_trilha1_seo`, v0.90.0):**

> Branch derivada de `feature/app-mobile` (por isso a base era v0.88.0; como a `main` já usou v0.89.0 para
> outro trabalho, o bump aqui foi para **v0.90.0** para não duplicar número de versão). Reúne 3 entregas.

- **Gamificação da Trilha — Power-ups (novo módulo `modules/powerup`):**
  - **Nível da Trilha** (separado do XP global 1–6): dois contadores por acerto na Trilha (`RoletaService.submitAnswer`)
    — **global** (`user_progress.trilha_level`/`trilha_correct`, guardado para ranking futuro) e **por trilha/matéria**
    (`user_trilha_levels`, é o que concede o power-up). Curva `TrilhaLevelCurve`: **5 acertos → +1 por nível → teto 13**.
  - **Power-up ao subir de nível POR TRILHA:** sorteio **ponderado por raridade** (`PowerUpService.draw`), vai para um
    **inventário acumulável compartilhado** (`user_power_ups`), com **splash de comemoração** (confete Lottie) e opção de
    **dobrar**: Free assiste ao **AD (simulado por ora — TODO AdMob/AdSense real)**, Premium recebe **dobrado automático**.
    Ledger `power_up_grants` sustenta o dobrar idempotente. Splash e progresso vêm **inline** no `SubmitRoletaAnswerResponse`
    (`trilhaProgress` + `powerUpGrant`), sem polling.
  - **Os 4 power-ups (seed V73), ativáveis na partida** (`POST /api/roleta/sessions/{id}/powerups/{code}/activate`):
    **Pular questão** (avança sem perder coração), **Responder a questão** (revela a correta + comentário — resolvido no
    servidor, gabarito nunca exposto antes), **Remover incorretas** (oculta 3 erradas, sobra correta + 1), **Dar um coração**
    (+1 coração — **só Free**; Premium é bloqueado). HUD no palco (badge Nível + barra), barra de power-ups e reveal.
  - **Endpoints:** `GET /api/roleta/powerups` (inventário), `POST /api/roleta/powerups/grants/{id}/double` (dobrar),
    `POST /api/roleta/sessions/{id}/powerups/{code}/activate` (ativar).
- **Catálogo de power-ups parametrizável no admin (`/admin/powerups`, ADMIN-only):** `AdminPowerUpController`/`Service` +
  `AdminPowerUpDtos` — `GET`/`POST`/`PUT {code}`/`DELETE {code}`/`PATCH {code}/active` (CRUD: nome, descrição, ícone Material,
  raridade COMMON/RARE/EPIC, **peso** do sorteio, **Só Free**, ativo, ordem). Nova página Angular (seção Conteúdo, ícone ⚡)
  + `admin-powerups.service.ts`. Tudo o que a tela edita já é respeitado pelo motor (peso→probabilidade, Só Free→exclui
  Premium, ativo→entra no sorteio).
- **questionCode do JSON na revisão de provas:** o import passou a guardar o `questionCode` **original do JSON**
  (`questions.source_question_code`, migration **V72**, antes de qualquer namespacing de unicidade); a tela
  **Editar/Revisar prova** exibe um chip **"questionCode:"** ao lado do "Código:" (ambos copiáveis). Backfill = `question_code`.
- **Migrations:** **V72** `add_source_question_code_to_questions`, **V73** `create_trilha_levels_and_powerups`
  (`user_trilha_levels`, `power_ups` [+seed dos 4], `user_power_ups`, `power_up_grants` + colunas em `user_progress`).
  Migration livre: **V74**.
- **Testes:** backend **605 → 622** (`TrilhaLevelCurveTest` 3, `PowerUpServiceTest` 7, `AdminPowerUpServiceTest` 7;
  `RoletaServiceTest` 32 verde com o mock do `PowerUpService`); frontend **232**; builds limpos.
- **Pendências desta entrega (registradas honestamente):** (1) **viés de dificuldade por Nível da Trilha** (níveis altos →
  questões mais difíceis) **não** ligado ainda; (2) **AD real** (rewarded AdMob/AdSense) — hoje simulado; (3) app mobile
  consome os novos campos → segue na `feature/app-mobile`.

**Trilha Infinita — nova trilha por tipo de prova com TODAS as questões (2026-08-10, branch `feature/trilha-infinita`, v0.88.0 — deploy backend + web):**

Nova trilha na Roleta/Trilha: **"Trilha Infinita"**, uma por **família de prova** (ENEM, FUVEST, …), reunindo **todas as questões daquele tipo — todas as matérias e dificuldades** (só escolha única). Símbolo **∞ animado**. Nasceu junto com o app (o consumo mobile segue na `feature/app-mobile`); backend + UI web deployados na `main`.

- **Backend:** `TrilhaItem.infinite` (novo campo). `RoletaService.getTrilhas` acrescenta uma trilha por `exam_type` (`findDistinctExamTypes`) com id **`infinita:<TIPO>`** (não-UUID, tratada à parte), sempre liberada (fora do gate de XP), com contagem total e por dificuldade e isolamento por seção. `getQuestionsForTrilha` detecta o prefixo `infinita:` e serve todas as questões do tipo (novas queries `findByExamTypeWithOptions`/`countByExamType`/`countDifficultiesByExamType`). Sessão/retomada reaproveitam o fluxo existente (id passa como string; path encodado). Testes: `RoletaServiceTest` **30 → 32**.
- **Web:** `TrilhaItem.infinite` no modelo; card renderiza `.tc-infinity` (∞ com gradiente teal→lime fluindo + bob, `_answer-theme.scss`) e um brilho teal sutil; a Trilha Infinita **nunca some pelo filtro de Área** (abrange todas). Filtros de Prova/Dificuldade/Seção seguem valendo.
- **Sem migration.** Em produção (provas ENEM/FUVEST reais) os cards aparecem no topo da seleção.

**Nota TRI por área no card de "Concluídos" + fix do scroll ao topo no web (2026-08-07, branch `fix/nota-tri-e-scroll-web`, v0.87.0 — deploy só-frontend):**

Correções de frontend nascidas junto com os ajustes do app mobile (que seguem na branch `feature/app-mobile`); deployadas na `main` de forma **isolada** (só web, sem levar o app nem o backend V71/push-token para produção). Build de produção limpo; validado local (web).

- **Nota TRI por área no card de simulado concluído (Simulados › Concluídos):** o card mostrava só acertos + % ("Taxa"). Agora, ao abrir a aba, cada tentativa concluída busca `GET /api/attempts/{id}/result` (sob demanda, `forkJoin`, cacheado por `resultsLoaded`) e exibe a **nota TRI discriminada por área** que o aluno fez (ex.: Matemática, Linguagens e Códigos), uma linha por área com a nota — mesma linguagem visual do card "Sua nota" da revisão (tokens teal, tema-aware via `:host-context(html.dark)`). Fallback quando não há TRI calibrada: faixa estimada do ENEM (`min–max /1000`); correção simples segue só com o %. `simulados.component.{ts,html,scss}`.
- **Scroll ao topo ao passar de questão — corrigido no web (simulado, trilha/roleta e revisão):** o `window.scrollTo` não funcionava porque o **container de rolagem real é o `<body>`** (`styles.scss`: `html,body { overflow-x: hidden }` + `body { height: 100% }` faz o `overflow-y` computar para `auto`), e `window.scrollTo` age no `document.scrollingElement` (o `<html>`). Novo scroll robusto que zera **todos** os candidatos (`window`, `document.scrollingElement`, `<html>`, `<body>`), aplicado em `simulado-execucao` (já chamava no `goTo`, agora mira o elemento certo), **roleta/trilha** (`advanceToNext`, não tinha) e **revisão** (`goTo`/troca de filtro, não tinha). No app mobile o equivalente é a `key` por questão na `ListView` (ver `PROGRESSO_MOBILE.md`).

**Kickoff do App Mobile (Flutter) — scaffold + primeira fatia vertical + endpoint de push (2026-08-05, branch `feature/app-mobile`, v0.84.0):**

Início da Fase Mobile após o web em produção. Decisões travadas: **Android primeiro · Riverpod · app só free (compra no site, sem IAP agora) · push no MVP (Firebase/FCM)**. App vive em **`mobile/`** no monorepo (não interfere no pipeline web/backend).

- **Backend — único contrato novo do app:** `POST /api/users/me/push-token` (registra token FCM/APNs; upsert por token — dispositivo relogando com outra conta migra o token; normaliza ANDROID/IOS/WEB). Migration **V71** `push_tokens` + módulo `modules/push` (entity/repo/DTO/service) + endpoint no `ProfileController`. Testes: `PushTokenServiceTest` (5) + context load. Suíte backend **598 → 603**.
- **Mobile — scaffold Flutter (primeira fatia vertical, compila e gera APK):** Clean Architecture leve (`lib/core` + `lib/features`), **Riverpod**. Fundação: `dio` + interceptor JWT (Bearer + **refresh single-flight**, espelha o web), `flutter_secure_storage`, tema com os tokens do design system (teal/lime/coral + Inter), `go_router` com guarda de auth. Telas: **Login → Início (`GET /dashboard/me`) → Simulados (`GET /exams`)**. `push_repository` com a chamada pronta ao endpoint novo (falta obter o token FCM). Pasta `android/` gerada (`applicationId com.sapiamente.sapiamente_app`, compileSdk/targetSdk 36 pelos defaults do Flutter 3.44). Sentry removido do scaffold (versão atual com Kotlin 1.6 incompatível — volta depois).
- **Ambiente de build validado (nesta máquina):** **Flutter 3.44.8 (stable)** instalado em `C:\Users\arthu\flutter` (+ PATH). **Android SDK instalado headless** (cmdline-tools, platform-tools, platform 35+36, build-tools 35+36, CMake, licenças aceitas; `flutter config --android-sdk`). **`flutter analyze` limpo** e **`flutter build apk --debug` com SUCESSO** (`app-debug.apk`). Falta só um emulador/dispositivo Android para *rodar* (Android Studio → Device Manager).
- **Próximas fatias:** tela de cadastro (`/auth/register`), execução do simulado (iniciar/responder/finalizar/resultado+TRI/revisão), Trilha/Perfil/Desafios/Loja, Firebase/FCM (obter token → `pushRepository.registerToken`), login Google nativo, modo escuro, Sentry, testes. Doc de setup em `mobile/README.md`.

**Migration livre:** V72.

---

**Correções pré-deploy: bug $/& no MathJax, ordenação+busca em provas, question code copiável, sessão com aviso de expiração, botão "Entrar" da landing, nota na revisão e legibilidade do gabarito no dark (2026-08-05, branch `fix/correcoes`, v0.81.0–0.83.0):**

Pacote de correções pedidas antes do deploy. Frontend **223 → 232** verdes; backend `AttemptServiceTest` **27 → 29**; builds de produção limpos; validado local.

- **Nota do aluno na revisão (v0.83.0):** em Simulados › Concluídos › Rever questões, a nota exata (score + TRI) não aparecia — só a grade/questões. A nota **não é persistida** (só vinha no `finish`), então foi criado o **GET `/api/attempts/{id}/result`** (read-only, exige dono + tentativa FINISHED) que **recalcula a mesma nota do encerramento sem efeitos colaterais** (não credita XP/streak/trilha/conquistas nem regrava). Refatorado o helper `assembleResult(...)` reusado por `finalizeAttempt` (xp/conquistas reais) e `getResult` (xp=0, vazio). Front: card **"Sua nota"** separado, abaixo da grade — TRI por área (com procedência/escala INEP) ou faixa `min–max /1000` (ENEM aproximado) ou percentual (correção simples), nos tokens do sistema. Testes: `getResult` retorna nota sem efeitos colaterais + rejeita se não finalizada.
- **Legibilidade do gabarito no modo escuro (v0.83.0):** em `html.dark`, os fundos soft (`--ok-soft`/`--wrong-soft`) ficam escuros mas as cores de texto do gabarito (`--teal-ink`/`--coral-deep`) são escuras e não invertem → **texto escuro sobre escuro** (veredito "✓ Você acertou…" e comentário da correta). Fix via `:host-context(html.dark)` na revisão: acerto → `--lime`, erro → `--coral`; números do card "Sua nota" → `--teal`. Modo claro intocado.

- **Bug visual `$`/`&` nas questões (v0.81.0):** causa-raiz era o MathJax registrar `$…$` e `$$…$$` como delimitadores (`index.html`). Qualquer texto com dois cifrões ("R$ 5 a R$ 10", "$10") era "comido" como fórmula, e `&` dentro disso quebrava o LaTeX. **Fix:** removidos os delimitadores `$`/`$$`, mantidos só `\(…\)` e `\[…\]` — o `FormatTextPipe` **sempre** emite `\(…\)` para `|math|`, então nenhum conteúdo legítimo depende de `$` (confirmado no seed). Vale p/ **todas as questões, sem reimportar**; `&` em texto normal também fica resolvido (sem math acidental, renderiza como `&`). ⚠️ **Não reintroduzir `$`/`$$` como delimitador.**
- **Admin → Editar provas (v0.81.0):** cabeçalhos de coluna clicáveis (Prova/Tipo/Ano/Questões/Status) com seta asc/desc + busca **inteligente** (insensível a acento/caixa, multi-termo — ex.: `enem 25 mat` acha "ENEM 2025 — Matemática") por nome/código/tipo/ano/status. Tudo client-side (`norm()` via NFD; `.adm-th-sort`/`.adm-sort-ico` no `_admin-theme.scss`).
- **Simulados (aluno) (v0.81.0):** caixa de busca inteligente (`.simx-search`) + combo **"Ordenar"** (Nome A→Z/Z→A, Ano mais novo/antigo), somados aos filtros Prova/Ano/Tipo. Client-side. *(Obs.: banca/tags não estão no payload da lista; a busca cobre os campos disponíveis.)*
- **Question code copiável (v0.81.0):** o `q.code` já aparecia na tela Revisar/Editar prova, agora é um chip **"Código: …"** com botão de copiar (`copyCode` → clipboard). No **Inserir/upload** o código ainda não existe (nasce no servidor ao enviar).
- **Sessão (v0.81.0):** **refresh single-flight** no `AuthService` (chamadas concorrentes compartilham UMA renovação — elimina os **logouts espúrios** do refresh concorrente que derrubava usuários ativos). Novo **`SessionService`** (idle-timeout): refresh silencioso proativo (90s antes de expirar) + **modal de aviso** (`SessionWarningComponent`, montado no `app.ts`) 2 min antes de encerrar por **30 min de inatividade** (`IDLE_LIMIT_MS`, ajustável) com "Continuar conectado"/"Sair"; qualquer interação cancela o aviso. **Durante o simulado** (`beginExam`/`endExam` em `simulado-execucao`) a sessão fica **travada viva** — só volta às regras normais em Finalizar/Pausar (ou ao sair da tela); o interceptor não desloga em modo-prova. Testes novos: `SessionServiceTest` (5) + `AuthService` single-flight/exp (4).
- **Botão "Entrar" da landing (v0.82.0):** no celular parecia texto comum (era `<a class="link">`). Virou **botão contornado** (`btn btn-secondary btn-sm`), par do "Criar conta" (preenchido). Header enxuto no mobile (`.top-actions .btn` largura auto — regra global estica p/ 100% —, gaps/padding reduzidos ≤520px e marca menor ≤380px) para os dois botões caberem ao lado do logo.

**Migration livre:** V71 (nenhuma migration nesta branch — só frontend + `index.html`).

---

**Correções de qualidade de vida: comentários no preview, tabulação, corações >5, conteúdo de desafio e overwrite de imagem no R2 (2026-07-27, branch `correcoes-qualidade-de-vida`, v0.80.0):**

Pacote de 4 correções pedidas antes do deploy. Backend **584 → 596** / frontend **217 → 223** verdes; builds de produção limpos; validado local (backend reiniciado com a mudança do R2).

- **Comentário por alternativa na pré-visualização (admin → Inserir/Revisar prova):** o modal "como o aluno vê" passou a exibir o `answers.comment` (explicação didática) abaixo de cada alternativa — sempre esteve no modelo/edição, só não era mostrado no preview. Aviso "Sem comentário cadastrado" quando vazio; `openPreview` já tipografa MathJax, então `|math|` no comentário renderiza. (`admin-prova-revisar` HTML + `.pvo-comment*` em `_admin-theme.scss`.)
- **Tabulação (2 bugs de renderização, valem p/ todas as questões, sem reimport):**
  - **Recuo de 1ª linha do parágrafo `|t:t|`** — `.fmt-p` ganhou `text-indent: 2em` (o original impresso recua cada parágrafo; o app colava na margem).
  - **Salto de linha indevido em imagens/legendas** — nova etapa 11 do `FormatTextPipe` colapsa `<br>` (de `|t:l|`) encostados em blocos (`<img>`, `.fmt-legenda`, `.fmt-titulo`, `.fmt-center`, `.fmt-p`); o bloco já quebra a linha, então o `<br>` extra gerava o espaço em branco grande entre charge e legenda. Quebras entre texto puro preservadas.
- **Corações podem exceder o máximo (prêmios/compras), recarga só até o máximo (`HeartsService` + `HeartsRefillJob`):** `addPurchased` (recompensa diária + loja) deixou de aplicar `Math.min(max, …)` — quem tem 5 e ganha 1 fica com **6**. Novo helper `syncRefillWindow` mantém a invariante "janela de recarga existe ⇔ `lives < max`": com `lives >= max` (inclusive acima) nada em contagem; ao cair abaixo de 5 a recarga inicia e reabastece **só até 5** (`applyDueRefill`/job nunca reduzem excedente; `status()` usa `Math.max(lives, max)`).
- **Escolher o conteúdo do desafio (admin → Negócio → Desafios):** filtro por **disciplina**. Migration **V70** (`challenges.content_filter`) + campo na entidade/DTOs; `AdminChallengeService` persiste (só p/ metas de questão — `CONTENT_AWARE_GOALS` = `ANSWER_QUESTIONS`/`CORRECT_STREAK`) e expõe `GET /api/admin/challenges/subjects`. `ChallengeProgressService` ganhou overloads com `subject` + gate `matchesContent` (sem filtro conta sempre; com filtro só casa a disciplina, ignorando caixa; evento sem subject não casa desafio filtrado). Callers passam o subject: Roleta, Simulado, Morte Súbita, Maratona, Desafio Diário. Front: dropdown "Conteúdo (disciplina)" só para metas de questão + coluna na tabela.
- **Overwrite de imagem no R2 aparecia como "não sobrescrito" (era cache):** `putObject` sempre sobrescreve; o problema era o header `Cache-Control: immutable, max-age=1 ano` numa URL fixa → CDN/navegador serviam a versão antiga por um ano. Fix: `R2Config.cacheControl` **configurável** (env `R2_CACHE_CONTROL`), **sem `immutable`**, default `public, max-age=300, must-revalidate` (revalida por ETag → re-upload aparece). No admin, cache-bust imediato: `ImageUrlService.getUrl(code, version?)` + arg opcional `cacheBust` no `FormatTextPipe` anexam `?v=<token>`; a pré-visualização da revisão renova o token a cada abertura (chave de cache diferente → busca os bytes atuais, mesmo em objeto já cacheado). Telas do aluno sem bust (cache normal).
- **Testes:** backend +12 (`HeartsServiceTest` overflow/recarga, `AdminChallengeServiceTest` filtro/subjects, `ChallengeProgressServiceTest` gate de conteúdo, `R2StorageServiceTest` cache-control); frontend +6 (`format-text.pipe.spec` colapso de `<br>`/bust, `image-url.service.spec` `?v=`). Migration livre: **V71**.

---

**Hardening de segurança (varredura completa) + filtro Trilha "Todos" + hero da landing (2026-07-22, branch `fix/hardening-seguranca`, v0.79.0):**

Após uma **varredura de segurança em 4 frentes** (auth/acesso, injeção/XSS/upload, secrets/config/headers, frontend/lógica de negócio), implementadas as correções acionáveis. Backend **584** / frontend **217** verdes; builds limpos; validado local. (Prioridade #1 — rotação da chave do service account Google vazada no histórico — feita fora do código pelo usuário.)

- **[ALTO] Anti-farm na Roleta** (`RoletaService.submitAnswer`): a mesma questão não pode ser respondida 2× na sessão (novo `RoletaSessionAnswerRepository.existsBySessionIdAndQuestionId`) e a alternativa **deve pertencer à questão** enviada (antes a opção era buscada solta e aceitava qualquer id correto). Isso torna o crédito de XP/moedas idempotente por questão e fecha o farm que inflava ranking/nível/loja. +2 testes.
- **[MÉDIO] Suspensão de conta aplicada de verdade**: `GoogleAuthService` bloqueia conta suspensa (espelha o login por senha); `UserDetailsServiceImpl` reflete `status` em `enabled`; `JwtAuthenticationFilter` **rejeita conta desabilitada por requisição** (vale já, mesmo com access token não expirado).
- **[MÉDIO] Actuator + webhook**: `metrics` removido da exposição (`application.yml` → `health,info,prometheus`) — `/actuator/metrics` era legível por qualquer autenticado; `WebhookSignatureVerifier` **fail-closed em prod** (segredo ausente → 401, em vez de fail-open). +1 teste.
- **[BAIXO] Simulado** (`AttemptService.submitAnswer`): a questão deve pertencer ao **exame da tentativa**.
- **[BAIXO] Rate limit** (`RateLimitFilter`): troca de senha, e-mail-change (request/confirm), login Google e upload de avatar.
- **[BAIXO] MathJax** (`index.html`): extensão `ui/safe` bloqueia `javascript:`/`data:` em `\href` (mitiga XSS via LaTeX).
- **[BAIXO] Headers do SPA** (`frontend/public/_headers`): nosniff, Referrer-Policy, X-Frame-Options, HSTS, Permissions-Policy, `frame-ancestors 'none'` — estavam perdidos na migração Pages→Workers. CSP `script-src/connect-src` completa fica como TODO (exige validar as origens externas em prod).
- **Filtros da Roleta/Trilha começam em "Todos"** — `applyPreferredArea/Section` viraram no-op (não pré-selecionam mais a preferência de área/seção na tela da Trilha).
- **Landing — hero padronizado**: no desktop o card "Resultado do simulado" ficava na frente do mascote; agora `.hero-art` é coluna (igual ao mobile) — **mascote em cima, card embaixo**, empilhados; `rotate` do card removido.
- **Deixado para depois (com motivo):** bump do Spring Boot 3.4.1 (precisa de rede + regressão), enumeração no cadastro (muda UX), tokens em localStorage (arquitetural SPA), corrida no resgate diário (migration de unique), e-mails em log (hashear), CSP completa do SPA (testar em prod).
- **Testes:** backend **581 → 584** (anti-replay da Roleta, webhook fail-closed); frontend **217**. Migration livre: **V70**.

---

**Filtros de Simulados · ajustes de dark mode · bandeiras no desktop (2026-07-22, branch `fix/ajustes-2`, v0.78.0):**

Pacote de correções de UI pós-v0.77.0 (frontend, + 2 campos no `GET /api/exams`). Backend **581** / frontend **217** verdes; builds limpos; validado local.

- **Filtros na lista de Simulados (aba "Disponíveis"):** 3 combos (`app-rf-combo`, padrão de Trilha > Dificuldade):
  - **Prova** = famílias distintas presentes (ENEM aparece uma vez, não por ano) + Todas.
  - **Ano** = anos distintos (desc) + Todos.
  - **Tipo** = seções presentes (Vestibular/Concurso/OAB/Residência) + Todos, **pré-selecionado pela preferência do onboarding** (mesma regra da trilha de progresso; cai p/ "Todos" se não houver prova da seção).
  - Filtro AND instantâneo + contador + estado vazio. Backend: `ExamSummaryDto.section` (derivado do examType) + `ExamListResponse.userSectionId`; teto de `size` do `GET /api/exams` **20→200** (a lista era paginada em 20 e cortava provas; agora carrega todas e filtra no cliente).
- **Ano duplicado no fim do nome do card removido:** `examLabel` não concatena mais `${title} ${year}` (o ano já vem no badge e no início do nome).
- **Dark mode — seletores no padrão do sistema (verde neon no dark, preto no claro):**
  - Abas de Simulados (`.sp.active`): no escuro passavam despercebidas (`--ink` sobre fundo escuro) → agora `:host-context(html.dark) .sp.active` usa `--lime` + brilho.
  - Pílulas do Perfil (`.pill.active`): trocado o **gradiente teal antigo** por `--ink` (claro) + `html.dark .pill.active` `--lime` (escuro), igual ao header/roleta.
- **Botão "Rever questões" (Concluídos):** trocado do gradiente teal para o **verde neon** do sistema (mesmo do `.btn-lime`: `--lime`/`--lime-deep` + `--teal-ink` + `--sh-lime`).
- **Botão "Continuar com Google" ilegível no dark:** fundo branco fixo (marca Google) com `color: var(--text-primary)` virava texto branco → invisível. Fixado em `#1f1f1f` no **login e cadastro**.
- **Bandeiras da seleção de língua sumiam no desktop:** eram emoji (🇬🇧🇪🇸) e o **Windows não renderiza emoji de bandeira** (só apareciam no mobile). Trocadas por **SVG inline** (Union Jack + Espanha) no card do simulado — renderiza em qualquer SO.
- **Testes:** `ExamServiceTest` (+section/userSectionId), `simulados.service.spec` (size 200 + userSectionId); demais ajustes são CSS/template. Migration livre: **V70**.

---

**Termos + Cookies (LGPD) · isolamento de trilha por seção/módulo · fix delete de prova (2026-07-22, branch `feature/termos-e-cookies`, v0.77.0):**

Pacote pré-deploy com 4 frentes (backend **581** / frontend **217** verdes; builds limpos; validado local).

- **Termos de Uso (com aceite "Eu aceito / Não aceito"):**
  - Backend: migration **V69** (`users.terms_accepted_at` + `terms_version`); `TermsPolicy.CURRENT_VERSION` (fonte única — bump reexige aceite); `POST /api/users/me/accept-terms`; `UserProfileResponse.termsAccepted` (compara versão gravada × vigente); o **cadastro grava o aceite** (`RegisterRequest.acceptedTerms` com `@AssertTrue`).
  - Frontend: página pública **`/termos`** (rascunho PT-BR revisável, com "Voltar" mantendo sessão); **checkbox obrigatório** no cadastro; **modal bloqueante** (`TermsConsentComponent` no `MainLayout`) que aparece p/ quem não aceitou (usuários antigos / Google) — "Eu aceito" grava, "Não aceito" desloga; links em Perfil, rodapé do dashboard/landing e login.
- **Consentimento de cookies (LGPD):** `ConsentService` (escolha em localStorage; `adsAllowed()` pronto p/ gatear anúncios) + `CookieConsentComponent` (banner Aceitar/Rejeitar + link à Política) montado na raiz (`app.ts`) — aparece em landing/auth/app.
- **Isolamento da trilha por seção/módulo (+ ENEM = Vestibular):** `StudySection` reescrito — **ENEM e FUVEST são Vestibular** (mesma trilha); seções: **Vestibular · Concurso · OAB · Residência**. `RoletaService.getTrilhas` passou a **filtrar** pela seção do usuário (não só priorizar) — cada módulo é jornada própria (posição 1 = XP 0); área preferida ordena dentro da seção; sem preferência mostra tudo. O **dashboard** usa o mesmo `getTrilhas` → trilha de progresso isolada; `DashboardResponse.sectionId` expõe a seção atual.
  - **Seletor de módulo na Trilha de progresso (Início):** trocado de pílulas para **filtro "Módulo"** (combo `app-rf-combo`, igual a Trilha > Dificuldade); `PUT /api/users/me/section` (`UserPreferencesService.setSection`, grava id canônico) + reload. **Módulos sem conteúdo aparecem bloqueados (🔒)** e não selecionáveis — `GET /api/sections` agora retorna `available` por seção (`SectionService` via `QuestionRepository.findDistinctExamTypes`). Onboarding: catálogo sem ENEM (virou família de Vestibular).
- **Provas (admin) — 2 correções:**
  - **Fix do 500 na substituição (`replace=true`):** `AdminProvaService.persistImport` faz `examRepository.flush()` após `deleteProva(old)` — força os DELETEs antes dos INSERTs da nova prova (senão o flush único do Hibernate roda INSERT antes de DELETE e colide no `exam_code`/`question_code` UNIQUE).
  - **Botão "Excluir" na lista "Editar provas":** o `DELETE /api/admin/provas/{id}` e o botão já existiam **só na Revisar**; agora cada linha de **Conteúdo → Editar provas** tem **Excluir** (confirmação + remove da lista) além de Editar.
- **Fix anterior desta branch (já validado):** "Fale Conosco" com botão **Voltar** mantendo a sessão + acesso via **menu do avatar / hambúrguer / rodapé** (v0.75.0–0.76.0).
- **Migrations:** V69 `add_terms_acceptance_to_users`. Migration livre: **V70**.
- **Testes:** backend **577 → 581** (`TermsPolicy`/aceite, `setSection`, isolamento por seção em `RoletaService`, `SectionService`, ajustes de `StudySection`/onboarding/dashboard); frontend **217** (specs de dashboard/perfil com `sectionId` + `UserService` mockado). *(Reconciliação local: o banco de dev tinha a migration das ligas aplicada como V66 [renumerada p/ V68 no merge]; ajustado o `flyway_schema_history` + recriadas as tabelas para o Flyway aplicar V68/V69 limpas — só ambiente local, prod intacta.)*

---

**Ajustes de UI: tela de Revisão no padrão + contagem da Trilha por dificuldade (2026-07-21, branch `fix/tela-revisao-padrao`, v0.72.0–0.73.0):**
- **Tela "Revisar meus erros" alinhada ao padrão (v0.72.0):** estava fora de formatação/cores/tamanho.
  Ganhou o **botão X de sair** no topo (padrão `.dc-close`, volta ao Início), passou a usar os **tokens do
  design system** (removidos os hex chumbados `var(--teal,#...)` que não batiam com o tema Energetic
  Premium): `--text/--text-mid/--text-dim`, `--teal-deep`, `--lime(-deep)`, `--coral(-deep)`,
  `--surface(-2)`, `--line(-2)`, `--r-sm`, `--display`. Cabeçalho, selo de origem, `.diff-pill` global e
  tamanhos espelhados na revisão-padrão do Desafio (`dc-review`); `max-width` 760px.
- **Contagem da Trilha reflete o filtro de dificuldade (v0.73.0):** na tela de Trilha (ex-roleta), ao
  filtrar por Fácil/Média/Difícil, o card mostrava sempre o **total** (`questionCount`). Novo helper
  `visibleCount(trilha)` exibe a contagem da dificuldade selecionada (`easyCount/mediumCount/hardCount`,
  já populados pelo backend); "Todas" mantém o total. Correção só de frontend.
- **Validação:** frontend **217** verdes; builds de produção limpos. Migration livre: **V69**.

**Ligas semanais com salas/coortes de ~30 (2026-07-21, branch `feature/ligas-semanais`, v0.71.0):**
- **Ligas estilo Duolingo:** 6 divisões (`LeagueTier` Bronze→Diamante) com promoção/rebaixamento semanal.
  Todo XP creditado (`XpService.credit`) alimenta o board `LEAGUE_XP` (semanal, `Mode.ADD`) — **funil único**.
- **Salas (coortes):** nasceu já com **salas de ~30** (não tier global). Migration **V68** cria
  `league_memberships` (divisão persistente) **e** `league_placements` (sala da semana: `user_id`+`cycle`
  → `tier`+`cohort`). No **1º XP da semana**, `XpService.credit` chama `LeagueService.ensurePlaced` que
  **empacota** o usuário numa sala do seu tier (última com vaga ou abre a próxima; tamanho em
  `gamification.league.cohort_size`, default 30). Placar e promoção/rebaixamento acontecem **dentro da
  sala**, preservando a disputa "sala de 30" com a base crescendo.
- **Fechamento semanal:** `LeagueResetJob` (segunda 00:05 BR) → `closeWeek()` reclassifica **cada sala**
  (top `promote_count` sobem, bottom `relegate_count` descem), idempotente por ciclo, com **guarda
  anti-sobreposição** (`effectiveCounts`: em sala pequena promoção tem prioridade, rebaixamento usa só o
  que sobra). Grava `last_result`/`last_result_cycle` na matrícula (banner "você subiu/desceu").
- **API/DTO/front inalterados pela coorte:** `GET /api/league/me` já entrega "o placar da sua sala"
  (zonas promoção/rebaixamento, sua linha, banner). Front: pílula **"Liga"** no card Ranking de `/desafios`.
- **Reconciliação:** branch era irmã do "Revisar meus erros" (ambas de v0.69.0); rebase na `main` (sem
  conflito real — Review intacto), migration renumerada **V66→V68** (prod já na V67), versão **0.71.0**.
- **Validação:** `LeagueServiceTest` (6 casos: aloca sala + ordena, empacota próxima sala cheia, não
  realoca, promove/rebaixa por sala, idempotência, sem alocações) + `XpServiceTest` com mock de
  `LeagueService`. **Sem ciclo de bean** (LeagueService não depende de XpService). Migration livre: **V69**.

**Revisar meus erros (repetição espaçada) + Trilha de progresso como 1º card (2026-07-21, branch `feature/revisar-erros`, v0.70.0):**
- **"Revisar meus erros" (Leitner):** feature nova de repetição espaçada. Toda questão que o aluno **erra
  em qualquer fonte** — simulado, trilha (roleta), Desafio Diário, Morte Súbita e Maratona — entra numa fila
  e volta para revisão até ser **dominada**. Algoritmo de **Leitner** (caixas 1–5): acertar na revisão sobe
  de caixa (espaça o retorno via `next_due_at`), errar volta à caixa 1; ao dominar, sai da fila (`mastered_at`).
- **Backend — módulo novo `modules/review/`:** `ReviewController` (`GET /api/review/summary`, `GET /api/review/next`,
  `POST /api/review/{questionId}/answer`), `ReviewService`, `QuestionReviewRepository`, entidade `QuestionReview`,
  DTOs e `ReviewServiceTest`. Migration **V67** `question_reviews` (uma linha por usuário+questão: `box`,
  `next_due_at`, `wrong_count`, `last_source`, `mastered_at`, único por `(user_id, question_id)`). Integração:
  ao errar, os 5 serviços chamam `reviewService.recordWrong(...)` com a origem (`SRC_SIMULADO/TRILHA/DAILY/SURVIVAL/MARATHON`).
- **Frontend:** módulo `modules/review/` (component + service + model), rota **`/revisar`** ("Revisar meus erros")
  e atalho/card no **Início** (aparece só quando há questões na fila; mostra vencidas × total).
- **Dashboard reordenado:** a **Trilha de progresso** passou a ser o **primeiro card** do Início (logo após a
  saudação/ofensiva), com o **espaçamento padrão** (22px) até os cards "Continuar trilha" e "Revisar meus erros".
- **Validação:** backend **554 → 567** (`ReviewServiceTest` + ajuste dos 5 testes de serviço com o mock do
  `ReviewService`) / frontend **217** verdes; build de produção do frontend limpo. Migration livre: **V68**.

**Revisão do Desafio do Dia + ajustes (2026-07-20, branch `feature/desafio-diario-revisao`, v0.66.0):**
- **Revisão pós-conclusão do Desafio do Dia:** ao concluir, uma **modal de opção** oferece "Verificar
  questões" ou "Voltar aos desafios e fechar". "Verificar questões" abre a **tela de revisão** (gabarito:
  alternativa correta em verde, a marcada errada em vermelho, origem 📄 + dificuldade, e a **explicação**
  = `comment` da correta sempre + a da errada marcada, igual à revisão do simulado). Botão "Verificar
  questões" também no card "Concluído" (revisão posterior). **Backend:** guarda as respostas do usuário
  (migration **V65** `daily_challenge_attempts.selected_answers`) no submit + `GET /api/daily-challenge/review`
  (gabarito + `comment` por alternativa). Frontend: nova view `dc-review` + modal (reusa `.metas-modal`).
- **MathJax na revisão:** o `effect` de typeset do componente não cobria a nova view → fórmulas apareciam
  cruas (`\(Q_2\)`). Adicionada a condição da view `dc-review` (lê `dcReview()`), agora tipografa igual ao jogo.
- **Padronização:** botão do Desafio do Dia "Começar" → **"Jogar"** (igual às outras dinâmicas); botão
  secundário da modal trocado de `.btn-ghost` (cru) para **`.btn-soft`** (par padrão `btn-lime`+`btn-soft`).
- **Corações de volta no header mobile:** o fix de mobile (v0.64.0) escondia o chip de **Vidas** a ≤560px;
  como agora os corações importam (Morte Súbita/Maratona), agora esconde **só o XP** a ≤430px, mantendo
  Vidas/Moedas/Recompensa. Budget de estilo do `desafios.component` elevado (16→24 kB) por causa da revisão.
- **Validação:** backend **552 → 554** (2 testes de `review`) / frontend **217** verdes; builds limpos. Migration livre: **V66**.

**Ajustes nos Desafios + Loja (2026-07-20, branch `feature/ajustes-desafios`, v0.65.0):**
Rodada de ajustes pedida pelo usuário (testada local antes do deploy):
- **Ofensiva (streak) travava:** o `streak_days` só era recalculado ao estudar (`XpService.updateStreak`); na
  leitura (login/dashboard/perfil) voltava cru e não decaía. Novo `XpService.effectiveStreak(progress)`
  (estático): **0 se o último estudo foi antes de ontem** (quebrou). Usado em `DashboardService`/`ProfileService`.
- **Origem + dificuldade nas questões dos Desafios:** as questões do **Desafio do Dia, Morte Súbita e Maratona**
  ganharam `origin` ("ENEM 2025", via `ExamOriginUtil`). No front, o cabeçalho mostra **no topo direito, na mesma
  linha: `📄 origem` + pílula de dificuldade** (grupo `.q-meta`) nos 3; o Desafio do Dia passou a exibir dificuldade.
- **Morte Súbita debita coração real:** o erro debita 1 coração (`HeartsService.consumeOnWrong`); exige ≥1 para
  iniciar (402); Premium não paga.
- **Maratona custa corações na entrada:** debita `gamification.marathon.start_hearts_cost` (default **1**, seed
  **V64**, editável no admin) via novo `HeartsService.spend` (402 se sem saldo); Premium grátis.
- **Metas em tempo real:** `ChallengeProgressService` era chamado só por Roleta/Simulado. Agora Desafio do Dia,
  Morte Súbita e Maratona também chamam os hooks; o front recarrega `loadMetas` (e o perfil) ao concluir cada jogada.
- **Loja — botões de preço "apagados":** o `.coin-pack` tinha `opacity: 0.78` + `filter: saturate(0.85)` (resquício
  do "Em breve"); removido → botões no lime cheio, iguais ao `.btn-primary` do Premium.
- **Validação:** backend **552** / frontend **217** verdes; builds limpos. Migration livre: **V65**.

**Correções de responsividade mobile (2026-07-20, branch `fix/mobile-responsivo`, v0.64.0):**
Ajustes para uso no celular via web (reportados pelo usuário):
- **Pills que estouravam a largura no mobile:** o `.pills` global (abas do Perfil: Visão geral/Evolução/
  Trilha/Configurações) e o `.simx-pills` (filtros de Simulados) eram `inline-flex` sem wrap/scroll →
  vazavam a tela. Agora `max-width:100% + overflow-x:auto` (rola horizontal, barra escondida) e os itens
  `flex-shrink:0; white-space:nowrap` (não quebram/encolhem).
- **Header desformatava conforme a fonte do aparelho:** adicionado `text-size-adjust:100%` no `html`
  (`styles.scss`) — impede o font-boosting dos navegadores mobile, causa clássica. Além disso, breakpoints
  do topbar: ≤560px compacta (gap/padding menores, esconde chip de Vidas) e **≤430px** esconde o chip de XP
  (visível no Início/Perfil), reduz logo-mark e paddings — o header não estoura mais.
- **Simulados:** título display e paddings reduzidos no mobile (≤620/≤400).
- Só CSS. Build de produção limpo. Validação final é no aparelho.

**🚀 Pagamento Asaas em produção FUNCIONANDO + CI/CD automático fechado (2026-07-20):**
Consolida o trabalho do dia (detalhes nas notas v0.60→v0.63 abaixo). Fecha as pendências **#1 (CI/CD)** e
**#2 (Asaas)** de `docs/DEPLOY_PRODUCAO.md`.
- **Pagamento validado de ponta a ponta:** assinatura (Pix) e Loja de moedas ligadas ao Asaas de produção.
  Cutover de secrets na VPS — com o **fix `$`→`$$`** no `.env` (o `$` inicial da `ASAAS_API_KEY` era
  interpretado pelo Docker Compose → chave chegava vazia). **billing_cycle** enum→varchar (**V63**) corrigiu
  o 500 ao salvar preço de plano. **Checkout:** o callback exige site cadastrado no Asaas → site cadastrado
  + **blindagem** (retry sem callback em 400, `AsaasApi`). **Webhook:** estava **desligado/interrompido** no
  painel → **reativado via API** (token fixado = servidor); o pagamento de teste foi **recuperado** por replay
  do webhook (assinatura de `primaldevsdevs@gmail.com` ficou ACTIVE).
- **CI/CD automático (pendência #1) fechado:** `deploy.yml` corrigido (`setup-buildx-action` p/ o cache
  `type=gha`; `cd /root/answer` fixo — o `${{ secrets.VPS_DEPLOY_DIR }}` vinha malformado e virava no-op;
  `script_stop: true` p/ erros falharem o job), **secrets `VPS_*`** cadastrados via `gh`, **pacote GHCR
  público**. Agora **todo push/merge na `main` deploya sozinho** (backend build→GHCR→VPS pull→recria→Flyway;
  frontend Workers). **Validado:** o deploy automático recriou o container e o Flyway aplicou a **V63**
  (`now at version v63`), health 200.

**Follow-ups do webhook Asaas + fix do checkout — mergeado e deployado via CI/CD automático (2026-07-20, `feature/webhook-405-e-teste` → main, v0.63.0):**
Itens (já em produção):
- **Checkout de plano dava 400 "Não foi possível comunicar com o gateway" (diagnóstico + blindagem):** o
  Asaas recusa o payment link com callback quando a conta **não tem site cadastrado** ("Não há nenhum
  domínio configurado… Cadastre um site em Minha Conta"). O `AsaasApi` já tinha fallback (recriar sem
  callback), mas dependia de casar o **texto** da mensagem (`isCallbackDomainError`) — falhou (acentos/
  encoding) e estourou o 400. Trocado por regra robusta: **se o pedido tinha callback e o Asaas retorna 400,
  recria sem callback** (independe do texto). Vale para assinatura e Loja de moedas. **Correção definitiva é
  operacional:** cadastrar o site `https://sapiamente.com` no painel Asaas (habilita o auto-redirect). Sem
  o site, o checkout passa a funcionar mesmo assim (sem retorno automático; o webhook ativa a assinatura).
- **GET no webhook → 405 (era 500):** o `GlobalExceptionHandler` engolia `HttpRequestMethodNotSupportedException`
  no catch-all `Exception` → 500 + log `unhandled_exception`. Adicionado handler específico → **405** silencioso
  (abrir a URL POST-only no navegador não gera mais ruído de erro).
- **`AsaasWebhookControllerTest` (MockMvc standalone):** 4 casos — POST token válido → 200 + delega; token
  inválido → 401 sem processar; evento não mapeado → 200; **GET → 405** (valida o fix). Verificador real com
  segredo de teste.
- Validação: backend **548 → 552** testes, 0 falhas. **Mergeado na main e deployado pelo primeiro deploy
  100% automático** (CI/CD); a **V63** foi aplicada pelo Flyway em produção neste deploy.

**Hotfix — salvar preço de plano no admin dava 500 (2026-07-20, `main`, v0.62.0):**
`PATCH /api/admin/plans/{id}` estourava 500 em produção. Causa: `plans.billing_cycle` foi criado como
**enum nativo** do Postgres (`billing_cycle_enum`, `V2__create_plans.sql`), mas a entidade `Plan` mapeia
`billingCycle` como **String** — o SELECT funciona (enum→texto implícito), mas o `save(plan)` faz UPDATE
de todas as colunas e o Postgres não tem cast implícito varchar→enum ("column billing_cycle is of type
billing_cycle_enum but expression is of type character varying"). Bug pré-existente; só apareceu ao editar
um plano (para o lançamento do pagamento). **Migration `V63__convert_plans_billing_cycle_to_varchar.sql`**
converte a coluna para `varchar(20)` e dropa o tipo (espelha a V28; confirmado que `billing_cycle_enum` não
era usado por mais nenhuma coluna — era o **último** enum nativo). **Hotfix aplicado direto no banco de
produção via Neon** (mesmo DDL, dentro de um `DO $$`) para destravar na hora — o backend em execução voltou
a salvar planos sem redeploy. A V63 é idempotente e será reaplicada (no-op) pelo Flyway no próximo deploy.

**Pagamento Asaas em PRODUÇÃO — cutover de assinaturas + Loja de moedas via gateway (2026-07-20, branch `feature/pagamento-asaas-prod`, v0.61.0):**

Fecha a pendência #2 do `docs/DEPLOY_PRODUCAO.md` (Asaas produção) e o TODO da Loja de moedas via gateway.
- **Cutover operacional (assinaturas):** no `.env` da VPS foram preenchidos `ASAAS_API_KEY` (produção),
  `BILLING_WEBHOOK_SECRET` e `ASAAS_SUCCESS_URL`; backend recriado. **Bug corrigido no `.env`:** a chave do
  Asaas começa com `$`, que o Docker Compose interpretava como variável (chave chegava **vazia** → Mock
  seguia ativo). Escapado `$`→`$$` na linha da `ASAAS_API_KEY`; confirmado no container (`ASAAS_API_KEY`
  167 bytes, `BILLING_WEBHOOK_SECRET` 65 bytes). `AsaasPaymentProvider` agora é o provider ativo → assinaturas
  cobram de verdade. Falta o smoke test de um pagamento real + cadastrar o webhook no painel Asaas.
- **Loja de moedas via Asaas (código):** `CoinStoreService.checkout` em prod cria uma **cobrança avulsa**
  (`AsaasPaymentProvider.createCoinCheckout` → payment link `DETACHED`, `externalReference =
  userId|packageCode|COINS`, callback `?checkout=success&coins=1`); o crédito ocorre no webhook —
  `AsaasWebhookTranslator` detecta o marcador `COINS` → evento interno `COINS_PURCHASED` → `BillingService`
  delega a `CoinStoreService.creditFromWebhook`. **Idempotente sem migration**: dedup pela referência
  `asaas:<paymentId>` no ledger `coin_transactions` (novos `CoinTransactionRepository.existsByUserIdAndReference`
  + `CoinService.alreadyProcessed`, `CoinPackageRepository.findByCode`). Respeita a parametrização do admin
  (entidade `CoinPackage` + flag `feature.coin_store_enabled`). Dev/test seguem creditando na hora.
- **Frontend:** o retorno `?checkout=success&coins=1` faz polling do perfil e confirma "Moedas creditadas 🪙"
  (guarda o saldo em `localStorage` antes de redirecionar para detectar o crédito).
- **Limitação MVP:** estorno/chargeback de moedas **não** debita (credita só no `PAYMENT_CONFIRMED`).
- **Interface `PaymentProvider`** ganhou `createCoinCheckout`; `MockPaymentProvider` lança (gateway não
  habilitado — só alcançável em prod sem chave). Corrigido comentário "(TODO)" obsoleto no `BillingService`.
- **Validação:** backend **540 → 548** testes (provider DETACHED + retry, translator COINS/ignora refund,
  crédito idempotente/dedup, delegação no billing) · frontend **217** + build de produção limpo.
- **Deploy:** frontend automático (Workers) no push; backend levado por **rebuild manual na VPS** (CI/CD
  automático segue pendente). *Follow-up:* `AsaasWebhookControllerTest` e2e; Loja de moedas avulsa validada
  em runtime só após um pagamento real.

**Fix de bugs visuais (2026-07-20, branch `fix/bugs-visuais`, v0.60.0) — em produção:**
Três correções de UI reportadas pelo usuário, todas frontend (deploy do frontend é automático no push da `main`):
- **Menu some "pelo aplicativo"/mobile:** em telas ≤880px o CSS fazia `.hdr-nav { display: none }` **sem
  substituto** — a navegação (Início/Trilha/Simulados/Desafios/Perfil) sumia e o app ficava sem menu.
  Adicionado **menu hamburguer** no `topbar.component`: botão ☰ (vira ✕) que aparece só quando a pílula
  central some, abrindo um **dropdown** com os mesmos itens (tokens do design system) + **backdrop** que
  fecha ao clicar fora; item/logout também fecham. Signal `menuOpen` + `toggleMenu()/closeMenu()`. Desktop
  intocado. No ≤880px o hamburguer aparece e `.hdr-stats` ganha `margin-left:auto` (empurra os controles à
  direita).
- **Botão "Encerrar maratona" era só texto:** em `desafios.component.html` o botão usava `.btn-ghost`, que é
  global mas **não** tem padding/raio/fonte próprios (só ganhava forma dentro do bloco de survival) → na
  maratona virava texto solto. Trocado para **`.btn-lime`** (botão primário auto-contido do design system).
- **Favicon era o ícone do Angular:** recortado o **rosto do mascote** (sapo, de `projeto-answer-sapo-login-512.png`)
  e gerados `frontend/public/favicon.ico` (multi-res 16/32/48/64), `favicon.png` (256) e `apple-touch-icon.png`
  (180); `index.html` com os `<link rel="icon">`/`apple-touch-icon`.
- **Validação:** build de produção do frontend limpo + **217** testes verdes. Backend intocado.
- **Próxima alteração planejada:** **pagamento** (ligar Asaas de produção — ver pendência #2 de
  `docs/DEPLOY_PRODUCAO.md`; hoje soft-launch grátis com MockPaymentProvider).

**🚀 PRIMEIRO DEPLOY EM PRODUÇÃO — Sapiamente no ar (2026-07-19/20, `main` v0.53.0→0.56.0):**

Documento completo: **`docs/DEPLOY_PRODUCAO.md`** (status + pendências). Fluxo do dia a dia:
`docs/FLUXO_DEPLOY_DEV_PROD.md`.

**No ar:** frontend `https://sapiamente.com` (Cloudflare Workers static assets), API `https://api.sapiamente.com`
(Cloudflare Tunnel → backend Docker na VPS Hostinger em Campinas/SP), banco **Neon `sapiamente-prod-sp`
(sa-east-1)**, imagens `cdn.sapiamente.com` (R2), e-mail **Brevo** (validado). Pagamento em **soft-launch
grátis** (MockPaymentProvider; Asaas desligado).

**Correções feitas no deploy:**
- **Frontend (v0.53.0):** `angular.json` não tinha `fileReplacements` → o build de produção usava o
  `environment.ts` de dev (`localhost:8080`). Adicionado + `environment.prod.ts` completo
  (`api.sapiamente.com`, `cdnBaseUrl`, `googleClientId`). Publicado no **Cloudflare Workers** via
  `frontend/wrangler.jsonc` (SPA `not_found_handling`).
- **3 bugs só-de-prod no boot (v0.54.0):** (1) `logback-spring.xml` com `<if>` do loki4j dentro de `<root>`
  abortava o boot → `<if>` envolve o `<root>`; (2) `ddl-auto` `validate`→`none` (schema usa NUMERIC onde o
  Java usa double; Flyway é a fonte de verdade); (3) `MockPaymentProvider` `@Profile` += `prod` (soft-launch
  sem Asaas ficava sem `PaymentProvider`).
- **Latência do banco:** Neon criado em us-east-2 (Ohio) e **migrado para sa-east-1 (SP)** — round-trip
  ~145ms→~14ms, `/api/plans` ~770ms→~90ms. Projeto de Ohio deletado.
- **Admin:** `primaldevsdevs@gmail.com` promovido a ADMIN no banco de SP (grant manual; V25 só concede se a
  conta existir no boot). Requer relogar para o token carregar a claim.
- **Contexto:** o deploy rodou **durante um outage do GitHub Actions**, então a imagem do backend foi
  **buildada na própria VPS** (sem o pipeline). O `git push` funcionou; só a API do GitHub estava fora.

**Pendências (ver `docs/DEPLOY_PRODUCAO.md`) — o deploy automático e o Asaas vão juntos:**
- **CI/CD automático:** cadastrar secrets `VPS_*` no GitHub (o `gh` já está logado), tornar o pacote GHCR
  público (ou `docker login` na VPS), e rodar o `deploy.yml` uma vez para publicar a imagem oficial no GHCR
  (hoje a imagem em prod é **local** da VPS). **Até isso, não usar `docker compose pull` na VPS** — use o
  rebuild manual.
- **Pagamento (Asaas prod):** `ASAAS_API_KEY` + `BILLING_WEBHOOK_SECRET` + URL do webhook — quando ligar
  cobrança (decisão do usuário: manter **grátis** por enquanto).
- **Brevo:** autenticar domínio (SPF/DKIM/DMARC). **Google OAuth:** origens/redirect do `www` + publicar
  consent screen. **`sapiamente.com.br`:** decidir redirect→`.com` ou 1ª classe. **Observabilidade/borda:**
  Prometheus/Loki/Grafana + Sentry DSNs + WAF/Turnstile.

---

**PD-3.1 — Trilha reconciliada + subníveis + correções (2026-07-16, branch `feature/pd3.1-trilha-subniveis`, v0.52.0):**

Fecha a decisão pendente da PD-3 (direção A) e reconstrói a trilha de progresso com subníveis; inclui
correções de anúncios (premium) e do modo alto contraste.
- **Reconciliação:** a "trilha de progresso" do Início deixou de ser os 10 nós temáticos fixos (`trail_nodes`,
  decorativos desde a PD-2) e passou a ser **gerada das trilhas jogáveis reais** da seção. `DashboardService`
  monta o trail a partir de `RoletaService.getTrilhas` (nós = trilhas, na ordem de desbloqueio por XP);
  `TrailNodeDto` ganhou `emoji` + `unlockXp`. Os nós são **clicáveis → /trilha**. (Os `trail_nodes`/
  `user_trail_progress` e `TrailService.advance/reachedPosition` ficaram órfãos — cleanup futuro, hoje inócuos.)
- **Modelo de nós achatado (grandes + subníveis):** o `TrailComponent` trata a trilha como uma sequência única
  de nós **numerados continuamente** (grande = 1, 5, 9…; subníveis = 2,3,4 · 6,7,8…). **3 subníveis** entre
  cada matéria (vão dividido em 4 partes de 25 XP); passo largo (520px) + amplitude vertical proporcional
  (curvas não achatam). Cada nó exibe seu **número** (o grande deixou de mostrar o emoji; o nome da matéria
  fica no rótulo abaixo).
- **Posição atual = XP ÷ passo-por-nó:** o anel "você está aqui" (+ faíscas + "faltam X XP") vai ao **nó exato**
  onde o XP está — **subnível OU grande** (subníveis contam como nível). Já passados ficam **verdes**; o atual
  fica **branco** (fundo surface + anel teal — verde é só p/ concluído); travados em cinza. A **linha neon
  (`--lime`) pisca** e preenche só até a posição atual (base cinza + fill por `stroke-dasharray`), crescendo em
  tempo real (o XP é `@Input` reativo). Cruzar um nó dispara pulso.
- **Anúncios — Premium nunca vê (2 bugs corrigidos):** (1) o **intersticial** da Trilha era disparado sem checar
  o plano; (2) o slot do **dashboard** usava `auth.currentUser().plan`, que é **hardcoded `'FREE'`** (o JWT não
  carrega o plano) → premium via anúncio. Agora o dashboard usa o **plano resolvido do payload** (`data().user.plan`,
  via `PlanResolverService`) e o intersticial checa `isFreePlan`; `isFreePlan` robusto a maiúsc/minúsc nos dois
  lugares. Só plano `free` vê anúncio (slot dashboard, rail e intersticial da Trilha).
- **Alto contraste (acessibilidade) — passou a funcionar:** o toggle já aplicava `html.high-contrast`, mas **não
  havia CSS** respondendo. Adicionadas regras em `styles.scss` (tokens de texto/borda reforçados no claro e no
  escuro + foco visível), sobre qualquer tema. Continua client-side/localStorage (persistir no backend = TODO).
- **Verificação:** backend **540** (`DashboardServiceTest` remockado p/ `getTrilhas`) / frontend **206 → 217**
  (`trail.component.spec` reescrito p/ o modelo achatado; +5 testes de `isFreePlan` do dashboard); builds limpos.
  Validado no runtime (`GET /api/dashboard/me` → nós = trilhas, `unlockXp` 0/100/200/300, estados por XP).

**Metas: seed inicial + polish de UI (2026-07-16, branch `feature/admin-challenges-crud`, v0.50.0):**
- **Seed (migration V62):** 5 metas iniciais para a tela não nascer vazia — Aquecimento diário (10 questões),
  Cinco na sequência (5 acertos), Maratonista da semana (50 questões), Três simulados, Semana cheia (7 dias
  de ofensiva). Cobrem os 4 goalTypes e os 2 escopos; **editáveis/removíveis no admin**.
- **Desafios (aluno):** a página deixou de se auto-limitar a 980px e passou a **preencher o layout central
  (1180px)**, como Início/Simulados. O card "Metas" virou um **botão na linha da saudação** ("🎯 Metas" com
  contador) que abre uma **modal** com todas as metas (barra de progresso, recompensa, selo de concluída),
  com **✕ de fechar** + fechar no backdrop.
- **Admin → Desafios:** formulário reescrito em **grade responsiva** (4→2→1 colunas, gaps consistentes;
  Código/Título em 2 colunas, Descrição na linha inteira), ações separadas por divisor e botões da tabela
  agrupados com gap. Subtítulo corrigido (o motor **já** vale para o aluno, não é mais "fase futura").
- **Verificação:** frontend build OK + **206** testes verdes; seed V62 aplicada e confirmada no runtime
  (`GET /api/challenges` retorna as 5 metas). Migration livre: **V63**.

**Motor do aluno das metas/desafios do admin (2026-07-16, branch `feature/admin-challenges-crud`, v0.49.0):**

O CRUD admin de `challenges` já existia (v0.29.0). Esta entrega fecha o pendente da Fase 8 fazendo as
metas configuradas pelo admin **valerem de verdade para o aluno**.

- **Modelo (migration V61):** `user_challenges` (progresso × meta × **ciclo**) — `UNIQUE(user, challenge, cycle)`.
  O **reset é lazy**: cada novo período = nova chave de ciclo (reusa `RankingPeriod.cycleKey`, DAILY→dia,
  WEEKLY→semana ISO, fuso BR) = nova linha em 0, sem cron. `completed_at` marca a conclusão (idempotência).
- **Motor (`ChallengeProgressService`):** roda **na transação do caller** (mantém o `user_progress` consistente)
  e é **defensivo** (qualquer falha é logada, nunca derruba o fluxo de responder/finalizar). Métodos por
  evento: `answeredQuestion` (ADD ANSWER_QUESTIONS), `finishedSimulado` (ADD FINISH_SIMULADO),
  `reachedCorrectStreak` (MAX CORRECT_STREAK), `reachedDailyStreak` (MAX KEEP_STREAK). Ao bater a meta,
  credita `rewardXp` (XpService) + `rewardCoins` (CoinService, `TYPE_CHALLENGE_REWARD`) **uma vez**.
- **Hooks:** `RoletaService.submitAnswer` (answered + correctStreak) e `endSession` (dailyStreak);
  `AttemptService.submitAnswer` (answered) e `finalizeAttempt` (finishedSimulado + dailyStreak). Cobre os 4
  goalTypes sem tocar no `XpService` (evita ripple nos testes).
- **Leitura do aluno:** `GET /api/challenges` (`ChallengeService`) → metas ativas válidas hoje + o progresso
  do ciclo; card **"Metas"** no `/desafios` (barra de progresso, recompensa, selo de concluída).
- **Verificação:** backend **535→540** (`ChallengeProgressServiceTest`, 5 casos; `RoletaServiceTest`/
  `AttemptServiceTest` ajustados) / frontend **206**; builds limpos. **Validado end-to-end no runtime**: meta
  `ANSWER_QUESTIONS` alvo 2 → após 2 respostas na roleta ficou `2/2 completed`, creditou 30 XP + 15 moedas
  (ledger `CHALLENGE_REWARD` × **1**), e a 3ª resposta **não** recreditou (idempotente). Migration livre: **V62**.

**Desafios — Dinâmicas de gamificação com ranking (2026-07-16, branch `feature/desafios`, v0.46.0→v0.48.0):**

Implementa os itens 1, 2.1 e a Dinâmica 3 do PDF de gamificação (`dinamicas_desafios_gamificacao.pdf`).
A tela **Desafios** deixou de ser placeholder: 3 cards jogáveis (um por dinâmica, com contador de reset
dia/semana/mês) + **ranking embutido** (no lugar da ofensiva), acessível **sem participar**, com seletor
em pílulas (estilo "Evolução") escolhendo qual board mostrar.

- **Fundação de ranking (v0.46.0):** `modules/ranking` genérico (board + ciclo) que alimenta as 3 dinâmicas.
  Migration **V56** `ranking_entries` (board, cycle, user, score, tiebreak — **V58** adicionou o tiebreak) +
  `RankingPeriod` (DAILY/WEEKLY/MONTHLY, `cycleKey` por ISO week) + `RankingService.record(board, period,
  user, value, tiebreak, mode)` com modos **MAX** (recorde) e **ADD** (cumulativo), `leaderboard(...)` e
  `rankOf(...)`. `GET /api/ranking/{board}` (top + a linha do usuário mesmo fora do top). Board por dinâmica
  em `RankingBoards` (DAILY_CHALLENGE, SURVIVAL, MARATHON).
- **Dinâmica 1 — Desafio Diário (v0.46.0):** `modules/dailychallenge` + migration **V57**. Bloco fixo de 5
  questões/dia (o MESMO para todos → ranking justo; sorteio determinístico pela data), **1 tentativa/dia**,
  relógio server-side. **Pontuação amigável 0–50** (10 por acerto; a velocidade vira **tiebreak**, não o
  número). `GET /api/daily-challenge` + `POST /submit`. Conclui mantendo a ofensiva (+XP).
- **Placar com foto + hover (v0.46.0):** `LeaderboardComponent` reutilizável — **troféu ouro/prata/bronze**
  no pódio (1º–3º), número a partir do 4º; **foto do usuário** (`GET /api/public/avatars/{id}` +
  `hasAvatar`); **cartão ao passar o mouse** (nome, rankings, conquistas via `GET /api/public/players/{id}`,
  `PublicPlayerService`). `UserAvatarRepository.findExistingIds` evita 404-spam.
- **Dinâmica 3 — Morte Súbita (v0.47.0):** `modules/survival` + migration **V59** `survival_runs`. Rodada de
  **dificuldade progressiva** (0–2 fácil, 3–5 média, 6+ difícil, com fallback), **1 vida** (morte súbita no
  1º erro), objetivo = **maior sequência de acertos**; recorde no board `SURVIVAL` (semanal, **MAX**).
  `POST /api/survival/start` (inicia/retoma) e `/answer`. Questão uma por vez, sem gabarito, correção
  server-side. Front: HUD (ofensiva/1 vida), feedback verde/coral + reveal, tela de fim (morte súbita/vitória)
  com posição no ranking.
- **Dinâmica 2 — Maratona (v0.48.0):** `modules/marathon` + migration **V60** `marathon_sessions`. Sessão
  **endless** (sem teto): cada acerto = base 10 × **multiplicador de combo** (+0,5× a cada 5 acertos seguidos,
  teto 3×); errar **zera o combo mas não encerra**; pontos **cumulativos** no board `MARATHON` (semanal,
  **ADD**). `POST /api/marathon/start` (inicia/retoma), `/answer`, `/end` (resumo + posição). Ao esgotar o
  acervo, reinicia (endless). Front: HUD (pontos + badge de combo "hot", +pontos flutuante), resumo ao encerrar.

**Decisões:** as três dinâmicas são **ranking-only** (sem economia de XP/moedas, exceto a ofensiva do Desafio
Diário); Morte Súbita usa **1 vida** (não tempo-limite); ficam como evolução os **Escudos/Modo Fantasma** (D3),
o **anti-cheat pesado** de bots/timing (D2) e as **notificações push** (D1).

**Verificação:** backend **445→535** (`RankingServiceTest`, `DailyChallengeServiceTest`, `SurvivalServiceTest`,
`MarathonServiceTest`) / frontend **206**; builds limpos. Cada dinâmica validada end-to-end no runtime
(start→acerto→erro→ranking). Migrations V56–V60 aplicadas. Branch `feature/desafios` (3 commits) pronta para
merge na `main`. Migration livre: **V61**.

**Exclusão de conta + acesso fixo às recompensas (2026-07-16, branch `feature/recompensas-presentes`, v0.45.0):**
- **Excluir conta (funcional):** o botão em Perfil → Configurações → "Zona de perigo" deixou de ser um TODO
  ("em desenvolvimento") e agora exclui de verdade. Backend: `AccountService.deleteAccount` (hard delete —
  remove `coin_transactions` e `roleta_sessions` [FK NO ACTION; respostas caem por CASCADE] e então o
  usuário; o resto cai por `ON DELETE CASCADE`; `contact_messages` fica com `user_id` nulo) +
  `DELETE /api/users/me` (`ProfileController`) + `deleteByUserId` nos dois repos. Frontend:
  `UserService.deleteAccount()` e `confirmDeleteAccount()` chama o backend, notifica e desloga.
  Verificado end-to-end (cadastro→login→DELETE 204→0 linhas em `users`) + `AccountServiceTest`.
- **Acesso às recompensas:** o chip 🎁 do header virou **fixo** (sempre visível; pulsa + selo só quando há
  prêmio a coletar; toca → abre o calendário, inclusive em modo leitura após coletar). `RewardService.openModal`
  carrega o calendário se ainda não veio. **X de fechar** no canto superior direito do modal (cinza `--text-dim`).
- Testes: backend `AccountServiceTest` verde; frontend build limpo + **206** testes verdes.

**PD-4 — Recompensas e presentes (2026-07-15, branch `feature/recompensas-presentes`):**
- **Calendário de login (7 dias)** que se repete: cada coleta diária credita o prêmio do dia; **dia 7 =
  presente semanal (voucher de simulado grátis)**; **dia 5 = coração (Free)**; **marco mensal** a cada 30
  dias coletados (cumulativo). Pular um dia **reseta o ciclo ao dia 1**. Idempotente por dia (fuso das
  configs). O bônus diário deixou de ser **auto-aplicado** ao abrir o perfil → virou **coleta explícita**.
- **Backend:** `RewardService` + `RewardController` (`GET /api/rewards/calendar`, `POST /api/rewards/claim`)
  + DTOs; **voucher no gate** (`AttemptService` consome 1 voucher antes de cobrar as 150 moedas);
  migration **V55** (`user_progress` += `free_simulado_vouchers`/`reward_day_index`/`reward_total_days` +
  5 knobs em `app_settings`); curva 1–7 no código (`daily_base_coins` + step). `applyDailyLoginBonus`
  marcado como superseded (não mais auto-chamado). `SettingKeys` estendido.
- **Frontend:** `RewardService` (TS) + models; **`RewardCalendarComponent`** — modal que abre no 1º acesso
  do dia com a **tira dos 7 dias** (o que cada dia dá), botão **Coletar** e **celebração animada** (confete
  + moeda Lottie + "+X moedas / +1 simulado grátis / +1 coração / marco mensal"); montado no `MainLayout`;
  **chip 🎁 pulsando no topbar** (reabre quando há prêmio); **"🎁 Grátis (presente)"** no card do simulado
  quando há voucher. Header (moedas/XP) atualiza na hora após coletar.
- **Verificação:** `RewardServiceTest` (11 casos: primeira coleta, consecutivo, reset, wrap 7→1,
  idempotência, voucher dia 7, marco mensal, coração Free/Premium, calendário/todayDay) + ajustes em
  `ProfileServiceTest`/`AttemptServiceTest` verdes; build de produção do frontend limpo; **206** testes
  de frontend verdes.
- **Refinamento futuro:** para um usuário novo, o modal de recompensa e o de onboarding podem sobrepor
  (recompensa por cima); a ordem ideal seria onboarding → recompensa.

**PD-3 (core) — Seções de estudo + onboarding parametrizado (2026-07-15, branch `feature/secoes-onboarding`):**
- **Modelo sem entidade nova:** enum `StudySection` (catálogo ENEM/Vestibular/Concurso/OAB/Residência +
  mapeamento seção→famílias de `exam_type`), com `resolve` (por id **ou** família: FUVEST→VESTIBULAR),
  `resolveFromExamTypes`/`idFromExamTypes`. **Seção guardada em `preferred_exam_type`** (reuso, **zero
  migração**).
- **Catálogo público:** `GET /api/sections` (`SectionController` + `SectionResponse`, no `permitAll`).
- **Onboarding:** valida a seção contra o catálogo e grava o **id canônico** (inválido → 400; vazio =
  pulou). Frontend: a 1ª pergunta virou "Qual seção você quer focar?", alimentada por `/api/sections`
  (default resiliente se o fetch falhar).
- **Trilhas por seção:** `getTrilhas` rotula `TrilhaItem.section` e **prioriza** (não oculta) — seção
  escolhida primeiro → área preferida → resto (ordenação estável; unlock por XP intocado). Nova **pílula
  "Seção"** na tela da Trilha (espelha o filtro de Área; só aparece com >1 seção — hoje só ENEM), pré-
  selecionada pela seção do perfil.
- **Verificação:** backend compila + `StudySectionTest` (6) e testes de onboarding (família→seção,
  inválida→400) verdes; `RoletaServiceTest` verde; build de produção do frontend limpo; **206** testes de
  frontend verdes.
- **Adiado (decidido, não implementado):** reconciliação da **trilha de progresso × trilhas jogáveis**
  (jornada gerada das trilhas reais, direção A) fica para a **PD-3.1** (ver item `[decidir]` na Fase PD-3).

**PD-2 — Roleta → Trilha (rename visível + rota) + desbloqueio por XP (2026-07-15, branch `feature/roleta-para-trilha`):**
- **Rename visível "Roleta" → "Trilha" (escopo: só o que o usuário vê + rota).** Decisão de escopo revista
  em execução: o rename **completo** (símbolos/tabelas/endpoints/pacote) seria ~843 ocorrências em ~111
  arquivos **e colidiria** com os dois conceitos "trilha" que já existem (a **trilha de progresso** do
  `TrailService` e as **trilhas** internas da própria roleta). Então trocou-se apenas a **camada visível**:
  - **Rotas:** `/roleta` → `/trilha` e `/roleta-demo` → `/trilha-demo`, ambas com **redirect de compat** da
    rota antiga; títulos das rotas atualizados. Navegações internas (topbar, dashboard, planos, onboarding,
    guest, landing) apontam para as novas rotas.
  - **Labels/textos do aluno:** topbar (menu "Trilha"), `<h1>` da tela, toasts/coach-mark, textos de Planos,
    Perfil (aba), Onboarding e o texto de compartilhamento. **Labels do admin** (nav, título, cabeçalhos de
    tabela, toasts) também para "Trilha".
  - **Mantidos como `roleta` (internos, invisíveis):** pacote Java, classes/serviços/DTOs/models, tabelas
    `roleta_*`, endpoints `/api/roleta`/`/api/admin/roleta`/`/api/public/roleta`, Swagger, CSS e nomes de
    arquivo. O link `/roleta` do e-mail de moedas segue funcionando pelo **redirect**.
- **Desbloqueio das trilhas por XP (item #5) + barra de progresso.** Trocou-se o modelo de desbloqueio: de
  **posição na trilha de progresso** (`reachedPosition`) para **limiar de XP**. A trilha na posição *i*
  (0-based) libera quando o **XP total do usuário** (o mesmo XP da trilha de progresso) atinge
  `i × unlock_xp_per_trilha`. Novo `app_settings` **`gamification.roleta.unlock_xp_per_trilha`** (default
  **100**, migration **V54** + `SettingKeys`). `TrilhaItem` ganhou `unlockXp`/`xpToUnlock`; `getTrilhas`
  calcula o lock por XP. No front, as trilhas travadas mostram uma **barra de XP** (XP atual/limiar) e
  "Faltam X XP para desbloquear" (badge `🔒 X XP`) no lugar do antigo "🔒 Etapa N".
- **Verificação:** backend compila + `RoletaServiceTest` verde (locking por XP; stubs de `reachedPosition`
  removidos); build de produção do frontend limpo; **206** testes de frontend verdes.
- Observações: a **PD-1 (Sapiamente)** vive na branch `feature/rename-sapiamente` (esta branch saiu da `main`,
  sem PD-1) — por isso os textos aqui ainda citam "Answer"; reconciliam no merge. Migration livre: **V55**.

**Landing page nova + scroll do simulado (2026-07-13, v0.39.0, branch `feature/alteracao_landingPage`):**
- **Landing (rota `/`) portada do mockup `answer-landing-mockup.html`:** barra de urgência com countdown do
  ENEM 2026, hero (copy + CTAs + card de resultado TRI + mascote), seções "Nota do ENEM na hora", "Como
  funciona", pilares, depoimentos, CTA final e footer com Fale Conosco. Fiação preservada (CTAs →
  `/roleta-demo`/login/registro, form ligado ao `ContactService`, redirect de logado, countdown com
  `OnDestroy`). CSS do mockup escopado ao componente (`:root`/`body` → `:host`).
- **Mascote:** o base64 de 327 KB embutido no CSS foi extraído para `assets/landing/mascot-answer.png` e
  referenciado por `var(--mascot)` — CSS da landing 340 KB → 15 KB; chunk 358 KB → 32 KB.
- **Scroll do simulado:** ao trocar de questão (Próxima/Pular/Anterior/grade) a página volta ao topo
  automaticamente (`goTo()` → `scrollPageToTop()`), evitando subir a página manualmente.
- Validado: build de produção limpo; frontend **206** verdes; landing + asset servindo (HTTP 200).

**Hardening pré-deploy (Fase 2.1) (2026-07-13, v0.38.0, branch `feature/seguranca-pre-deploy`):**
- Após auditoria do backend (subagente + verificação manual — o audit teve falsos-negativos: senha/e-mail/suspensão
  **já** eram auditados). Implementado, tudo backend-only e sem depender de deploy:
  - **Rate limit** em `POST /api/billing/coins/checkout`, `/api/questions/*/report`, `/api/admin/provas` (+`/images`)
  - **Headers:** CSP endurecida (`object-src 'none'`, `base-uri 'self'`, `form-action 'self'`) + novo **Permissions-Policy**
  - **`RequestSizeLimitFilter`** (`@Order(0)`): 413 para corpo não-multipart > 2 MB (`platform.security.max-json-body-bytes`)
  - **`ClientIp`** (best-effort, CF-Connecting-IP/XFF): IP nos eventos `user_login`/`login_failed`/`login_blocked_*`
  - **Cap** de resposta nas listagens admin que crescem (provas, exams, cupons) com log de truncamento
- Validado: **495 testes** verdes; headers conferidos no runtime (CSP/Permissions-Policy presentes; HSTS só sobre
  HTTPS, correto); filtro de 413 exercitado (2,2 MB → 413; corpo normal → 401). XSS (`FormatTextPipe`) e vazamento de
  erro (`GlobalExceptionHandler`) auditados como **✅ já cobertos**.

**Healthcheck externo (2026-07-13, v0.37.0, branch `feature/healthcheck-externo`):**
- **Blackbox Exporter** adicionado à stack (`observability/blackbox/blackbox.yml` + serviço no
  `docker-compose.observability.yml`, `:9115`): sonda *black-box* que faz `GET` no HTTP do app de fora
  do processo. Job `blackbox-http` no `prometheus.yml` (relabel padrão) sonda o backend
  (`/actuator/health`) e o frontend. Novo grupo de alertas `platform-blackbox`: `EndpointDown`
  (`probe_success==0`, critical), `ProbeSlow` (>2s), `SslCertExpiringSoon` (<14d, só https).
  Total: **12 regras / 4 grupos**. YAML validado (sem Docker local p/ promtool).
- **Monitor verdadeiramente externo (pós-deploy):** o Blackbox roda junto do app; para pegar host/borda/DNS
  caídos, usar **Cloudflare Health Checks** (probes globais da Cloudflare) apontando para
  `https://app.DOMINIO/actuator/health`. Requer a URL pública → fica para o deploy. Doc: seção 5 de
  `docs/OBSERVABILIDADE.md`.

**Alertas de observabilidade (2026-07-13, v0.36.0, branch `feature/observabilidade-alertas`):**
- **Regras de alerta Prometheus + Alertmanager** (`observability/prometheus/alerts.rules.yml` +
  `observability/alertmanager/alertmanager.yml`; Alertmanager adicionado ao
  `docker-compose.observability.yml`, UI `:9093`). **9 regras / 3 grupos**, só com métricas já
  existentes (sem mudança no backend): `BackendDown`, `HighErrorRate5xx`, `AuthUnauthorizedSpike`
  (401/403), `RateLimitSpike` (429), `HighLatencyP95`, `PaymentWebhookErrors`, `PasswordResetSpike`,
  `JvmHeapHigh`, `DbPoolSaturation`. Severidades critical/warning + inhibit rule.
- **Local:** receiver *null* (alertas visíveis nas UIs do Prometheus `/alerts` e Alertmanager `:9093`).
  **Produção:** descomentar canal e-mail (Brevo SMTP) ou Slack no `alertmanager.yml`. Doc: seção 5 de
  `docs/OBSERVABILIDADE.md`. YAML validado (sem Docker local para `promtool`).
- **Falta para fechar os alertas:** conectar o canal real de notificação + healthcheck externo.

**Fix visual (2026-07-13, v0.35.0, branch `fix/bugs-visuais`):**
- **Fantasma da imagem no rodapé ao rolar (simulado):** o fundo do app usava
  `background-attachment: fixed` no `body`, o que deixava "faixas/fantasmas" de imagens grandes
  (enunciado do simulado) no rodapé ao rolar — artefato de repaint do compositor. Movido para uma
  camada fixa dedicada (`body::before` com `position: fixed`), composta sem esse efeito. **Visual
  idêntico** (gradiente ainda ancorado à viewport, reage a tema/dark via `--app-bg`). Só
  `frontend/src/styles.scss`; build de produção limpo.

**Observabilidade — Fase 9 (2026-07-13, v0.34.0, branch `feature/fase9-observabilidade`):**
- Instrumentação completa **testável local**: Prometheus (`/actuator/prometheus`), stack
  `docker-compose.observability.yml` (Prometheus+Loki+Grafana provisionado), Sentry backend+frontend
  (no-op sem DSN; frontend lazy) e o **Dashboard admin acendendo séries/logs** via Prometheus/Loki
  (degrada a "Em breve" sem a stack). Doc `docs/OBSERVABILIDADE.md`.
- Verificado: backend **495** / frontend **206** verdes; `/actuator/prometheus` 200 (471 métricas);
  build de produção limpo (bundle inicial 421 kB). Stack Docker validada por revisão (Docker ausente local).
- Pendências acopladas ao deploy: DSNs do Sentry, subir a stack na VPS e **hardening do actuator na borda**.

**Deploy — decisões fechadas + fixes de scaffolding (2026-07-13, v0.33.0, branch `chore/deploy-scaffolding-fixes`):**
- Fechadas as decisões pendentes da Fase 9 (domínio segurado, VPS a contratar com spec KVM 2, soft-launch
  grátis com Asaas desligado). Novo **`docs/DEPLOY_RUNBOOK.md`** com o passo a passo completo de deploy.
- Corrigidos **dois bugs reais de scaffolding** que derrubariam a produção: `.env.prod.example` usava
  `CF_R2_*` (backend lê `R2_*`) e o `docker-compose.yml` não repassava `R2_*`/`BREVO_*`/`MAIL_*`/`APP_BASE_URL`
  ao container (imagens e e-mail de confirmação quebrariam). Só infra/docs — nenhum código de produto alterado.
- Ambiente local validado no ar (backend 8080 UP + frontend 4200 UP). Ver "Fase 9" para detalhes.

**Fix (2026-07-11, v0.32.2, branch `fix/ordem-questoes-por-posicao`):**
- **Ordem das questões seguia o `question_code` (= CO_ITEM do INEP), embaralhando a prova.** As questões
  calibradas têm `question_code = CO_ITEM` (número interno do item, sem relação com a posição na prova), e o
  app ordenava por ele (`ORDER BY q.questionCode`) → sequência fora de ordem e áreas misturadas. Adicionada
  coluna **`questions.position`** (migration **V53** + backfill pela ordem atual) preenchida no import
  (`persistQuestions`, `position = índice`= ordem da prova no JSON/PDF); `findByExamIdOrdered` e
  `findByExamIdWithOptions` passam a ordenar por `position ASC NULLS LAST, questionCode ASC` (fallback nas
  provas antigas sem posição). **Calibração intocada** — o casamento dos parâmetros é por `question_code`/id
  e o θ é order-independent; só a ordem de EXIBIÇÃO muda. Provas já importadas precisam de **re-import** para
  a ordem correta (o backfill preserva a ordem atual). Testes: backend **495** (`position` = ordem do import).
- **Versão no rodapé do dashboard:** `DashboardComponent` lê a versão do `package.json` (auto-sincroniza com
  o bump de versão) e mostra "Versão x.y.z" num rodapé discreto. Frontend **206** verdes.

**Fix (2026-07-11, v0.32.1, branch `correcaoBugInsercaoTRI`):**
- **`NoClassDefFoundError: AdminTriService$1` no `POST /api/admin/tri/import`:** o `switch (ItemStatus...)`
  gerava uma inner class sintética (switch-map, `AdminTriService$1`) carregada **tardiamente** — quando o
  `target/classes` ficava incompleto (recompile por baixo do `spring-boot:run`, que no Windows trava arquivos
  de classe), a inner class sumia e o switch estourava em runtime. **Não é bug de produção** (build do zero
  via `mvn clean package` sempre emite a classe), mas o `switch` de enum foi trocado por `if/else` na String
  de status (`classify` já devolve o `name()`) — elimina a inner class sintética e imuniza o método. Fix
  operacional: parar o backend, `mvn clean` e reiniciar. Suíte backend **494** verde.

**Entrega anterior (2026-07-11, v0.32.0, branch `feature/tri-equalizacao-e-lingua`):**
- **Equalização TRI (linking) — a nota agora vai à escala oficial do INEP.** O motor calculava só a
  **métrica interna** (`500 + 100·θ`), que não bate com a escala do INEP (ex.: MT ~640 interno vira ~700
  oficial). Novo passo linear por área: `nota = slope·(500+100·θ) + intercept`. Migration **V52**
  `exam_area_equating` (`slope/intercept/r/rmse/n_sample` por prova×área) + entidade/repo;
  `TriEnemScoringService` aplica quando a área é **100% calibrada** (MIXED/sintético ficam na métrica interna,
  rotulados como estimativa — novo flag `equalized` em `TriAreaScore`). Import `POST /api/admin/tri/equating`
  (só o CSV pequeno) + card **"Equalização TRI"** na revisão da prova. Resultado do aluno distingue
  **calibrado · escala INEP** × calibrado-não-equalizado × estimativa.
- **`D` validado empiricamente = 1.0 (não 1.7).** Investigação nos microdados reais (2024) mostrou que os
  `NU_PARAM` publicados do INEP estão na métrica **D=1.0** — r(D=1.0) ≈ 0,998 vs r(D=1.7) ≈ 0,982 contra a
  nota oficial (o `a` chega a ~5). A spec de referência usa 1.7 só para os parâmetros que *ela* calibra. O D
  original (1.0) já estava certo; comentários no código evitam "corrigir" pra 1.7. Input de D-scale no admin
  **travado em 1.0** (readonly).
- **Script offline `scripts/tri/gerar_equacao_enem.mjs`** (gera os coeficientes sem o backend tocar nos 2 GB):
  lê `ITENS_PROVA` + `RESULTADOS`, estima θ por EAP (D=1.0, 41 nós), regride a nota oficial → CSV
  `area;slope;intercept;r;rmse;n`. Trata LC por `TP_LINGUA` (seleção do bloco inglês/espanhol), itens
  anulados, streaming com early-exit e caderno dominante (ou `--coprova`). **Validado real: ENEM 2024 Azul e
  2023** (r ≥ 0,99 em quase todas as áreas; CN/MT 2023 com rmse maior). CSVs prontos em `Provas/Regra/`.
- **Auto-ligar seleção de língua no import:** qualquer import (JSON **ou** PDF) que traga questões de inglês
  **e** espanhol liga `hasLanguageSelection` sozinho (`QuestionLanguageUtil` ganhou overload por campos crus;
  `AdminProvaService.hasBothForeignLanguages`). Fecha a lacuna de o Dia 1 do ENEM não pedir a língua.
- **Docs:** `docs/CORRECAO_TRI.md` e `GUIA_IMPORTAR_PROVA_ENEM_CALIBRADA.md` atualizados com o passo de
  equalização (script + import), o `D=1.0` e o troubleshooting; README com o novo endpoint, migration e fluxo.
- Testes: backend **488 → 494** (equalização no scoring, import de coeficientes, MIXED-não-equaliza,
  auto-língua no upload); frontend **206** (build limpo). Revisão independente + suíte completa verdes.

**Entrega anterior (2026-07-09, v0.31.0, branch `fix/json-tri-matcher-por-area`):**
- **Casamento JSON × microdados por ÁREA (corrige 0/parcial no ENEM 2023+):** o microdados do INEP separa
  cada ÁREA num `CO_PROVA` distinto (ex.: 2023 — Linguagens 1–45 num caderno, Ciências Humanas 46–90 em
  outro). O `matchProva` agora agrupa as questões por área (`SG_AREA` ↔ `subject`) e casa cada grupo com o
  seu próprio caderno; compatível com o formato antigo (um caderno com todas as áreas). Validado real:
  ENEM 2023 Dia 1 = 95/95, Dia 2 = 90/90.
- **Import de parâmetros TRI: dedup por `CO_ITEM`** — o mesmo item aparece em vários cadernos do CSV; o
  import tentava inserir 2× o mesmo `question_id` → 500 (unicidade). Agora processa cada `CO_ITEM` uma vez.
- **Import de prova = SUBSTITUIR (replace):** colisão de `examCode` retorna **409** (não cria mais cópia com
  sufixo, que quebrava o casamento por `CO_ITEM`); o front confirma e reenvia com `replace=true`, que
  **apaga a prova anterior** (agora `deleteProva` também limpa `attempt_answers`/`roleta_session_answers` —
  bug latente em prova jogada) e reimporta com os códigos limpos. `AdminProvaController`/`upload` ganharam
  o param `replace`; `ExamAttemptRepository.deleteByExamId` + `RoletaSessionAnswerRepository.deleteByExamId`.
- **UX da aba JSON × TRI:** card **Correção TRI sempre visível** (o import de params independe da prova na
  tela); botão **Baixar JSON casado**; toggle **Juntar Dia 1 + Dia 2 (Completo) × provas separadas**; e
  `examCode` **distinto por dia** no modo separado (`ENEM_2024` → `ENEM_2024_D1`/`_D2`, evita colisão).
- **Guia novo:** `docs/GUIA_IMPORTAR_PROVA_ENEM_CALIBRADA.md` (passo a passo casar → importar prova →
  importar CSV → jogar, com troubleshooting e reset).
- Testes: backend **486 → 488** (`AdminProvaServiceTest`: 409/replace + `deleteProva` limpa filhos;
  `AdminTriServiceTest`: dedup); frontend **204 → 206** (`json-tri-matcher.spec`: área-split + `dayScopedExamCode`).

**Entrega anterior (2026-07-08, v0.30.0, branch `feature/LeitorPdf`):**
- **LeitorPdf — extração automática de PDF + cruzamento com gabarito (fecha pendência da Fase 7):** o upload de PDF deixou de ser `REVIEW_REQUIRED` manual e cria a prova em **DRAFT** já estruturada. Novo pacote `modules/admin/pdf/`:
  - `PdfExamExtractor` (Apache PDFBox 3.0.3): **leitura por 2 colunas** (`PDFTextStripperByArea`), segmentação "QUESTÃO N" + A–E **ancorada no último conjunto completo** (enunciado começando com "A" não vira alternativa), **limpeza de marca d'água/rodapé** (`ENEM2025…` mangled, área em CAIXA ALTA, "SUAS TECNOLOGIAS", cor+página, bullets U+2022), extração de imagens embutidas (dedup por hash) → R2.
  - `GabaritoPdfParser`: 2º PDF opcional (respostas) → `número → letra` marca a alternativa correta; trata **anuladas** e as colunas **inglês/espanhol** do Dia 1 separadamente.
  - `AdminProvaService` (enrich): **área/disciplina por faixa** (Linguagens 1–45/Humanas 46–90/Natureza 91–135/Matemática 136–180), **origem** (examType/ano do nome do arquivo → "ENEM 2025"), **marcação de língua** (1ª ocorrência do nº = inglês, 2ª = espanhol) + `hasLanguageSelection`, e **código de questão único** por importação (namespaced pelo `exam_code` → reimportar não colide). `AdminProvaController`/upload ganharam `@RequestPart gabarito`.
  - Frontend (`admin-provas`): dropzone do gabarito; card **"Dados da prova"** pré-preenchido no upload de PDF (nome/banca/ano/dia do nome do arquivo), **duração** (combo 30 min–10 h, passo 30) e **disciplina** (combo áreas do ENEM + Multidisciplinar), **aplicado** ao exame ao enviar (`PUT /provas/{id}`); nº de questões real da resposta.
  - Validado em provas/gabaritos reais do ENEM **2023–2025** (Dia 1 e Dia 2). Limites (rascunho p/ revisão): fórmula/imagem não viram texto; fragmentos raros de rodapé podem sobrar — sinalizados nos avisos.
- **Loaders com identidade (mascote + spinner) em toda a app:** dois componentes standalone novos em `shared/components`:
  - `app-mascot-loader` (`mascot-loader/`) — o **mascote (sapo) "dançando"** via animação CSS sobre o PNG da marca (`assets/mascote/projeto-answer-sapo-gamificacao-512.png`; pulo + gingado + squash + sombra pulsante), com rótulo e respeito a `prefers-reduced-motion`. Ligado nas **9 telas do aluno**: Início/dashboard, Simulados (lista/execução/revisão), Perfil (perfil + histórico + evolução da roleta), Planos, Roleta guest e confirmação de e-mail (dois fluxos).
  - `app-admin-spinner` (`admin-spinner/`) — **círculo girando + "Aguarde"** (anel teal). Substituiu o ícone estático `hourglass_top` em **15 estados de loading** de 11 páginas admin (dashboard, usuários, conteúdo, cupons, desafios, editar/revisar provas, roleta, mensagens, métricas, config). Estados de vazio/erro preservados.
- **Barra de progresso REAL no upload de provas/imagens (Inserir provas):** deixou de ser indeterminado — acompanha o **processamento no servidor**.
  - Backend: `ImportProgressRegistry` (progresso em memória por `jobId` gerado no cliente), instrumentado no `AdminProvaService` a cada **questão** persistida e a cada **imagem** gravada no R2; novo `GET /api/admin/provas/progress/{jobId}` (`ImportProgressResponse` `{phase, current, total, done}`). `upload`/`addImages` ganharam sobrecarga com `jobId` (API antiga e testes intactos).
  - Frontend: `admin-provas.service` usa `reportProgress`/`observe:'events'` (bytes de rede) **+** polling (400 ms) de `getProgress`; a barra mostra a fase real — *"Enviando arquivo… X%"* → *"Processando questões 45/90"* → *"Gravando imagens 3/12"* → conclui. Classe `.adm-progress` no `_admin-theme.scss` (gradiente teal → teal-deep).
- Cores 100% via tokens do sistema (`--teal`, `--teal-deep`, `--text-mid`, …). Testes: backend **474 → 486** (LeitorPdf: novos `pdf/PdfExamExtractorTest` e `pdf/GabaritoPdfParserTest` + `AdminProvaServiceTest` ampliado — extração, gabarito, língua, código único; ajuste do `ImportProgressRegistry`); frontend **204**; builds limpos.

**Entrega anterior (2026-07-06, v0.29.0, branch `feature/alteracoesAdmin`):**
- **Suporte da Roleta (admin):** nova entidade `roleta_trilhas` (migration **V48**) que **coexiste** com as trilhas por disciplina (virtuais). Página **Conteúdo → Roleta** (`admin-roleta.component`, 2 abas): CRUD de roletas curadas com gate **FREE|PREMIUM** e seleção **por tags** ou **por questões específicas** (picker `GET /api/admin/roleta/questions/search`), + aba **Métricas** (jogadas por roleta, tabela + ApexCharts). Backend: `AdminRoletaController/Service/Dtos`; `RoletaService.getTrilhas` anexa as curadas (fora do trail-unlock, `requiredLevel=0`) e `getQuestionsForTrilha` ramifica UUID→gerenciada / senão subject; `TrilhaItem` ganhou `planGate`/`premiumLocked`; player redireciona a `/planos` numa roleta premium (free). `RoletaSessionRepository.aggregateMetricsByTrilha`, `QuestionRepository.findByTagsWithOptions`/`searchSingleChoiceForPicker`.
- **Trilhas por disciplina editáveis (override):** migration **V51** `roleta_subject_overrides` (chave = subject) sobrescreve **nome/emoji/descrição** e o gate **FREE|PREMIUM** de uma trilha virtual, aplicada no player e no admin. Editadas em **modal** (`.adm-modal`) ao clicar Editar na linha; botão **Restaurar** volta ao padrão. Seletor de **emoji** (paleta de 32) no lugar de texto livre. `RoletaService.getTrilhas` e `AdminRoletaService.subjectTrilhaRows` aplicam o override; `PUT/DELETE /api/admin/roleta/subjects`.
- **Suporte aos Desafios (admin — scaffold CRUD):** migration **V49** `challenges` + módulo `modules/challenges` (`Challenge`/repo) + `AdminChallengeController/Service/Dtos`. Página **Negócio → Desafios** (criar/editar/ativar/remover; escopo DAILY/WEEKLY, meta, recompensa XP/moedas, janela). Motor de progresso do aluno = fase futura (placeholder do aluno intocado).
- **Metadados internos de questão (admin-only):** migration **V50** (`questions.internal_note` + tabela `question_metadata`). Na revisão da prova, seção **Metadados internos** por questão: **origem/fonte** (read-only, via novo `ExamOriginUtil` que `RoletaService`/`PublicRoletaService` passam a delegar), **tags** editáveis, **observação interna** e **chave-valor** — nunca vazados ao aluno (`QuestionResponse` intocado, com teste-guard). `UpdateQuestionRequest`/`ProvaDetailResponse.Question` estendidos; comentário didático por alternativa ganhou rótulo.
- Testes: backend **445 → 474** (`AdminChallengeServiceTest`, `AdminRoletaServiceTest` +override, `RoletaServiceTest` +merge/branch, `AdminProvaServiceTest` +metadados/guard); frontend **204**; builds limpos. Migrations V48–V51 aplicadas.

**Entrega anterior (2026-07-06, v0.28.0, branch `feature/Tutorial`):**
- **Tutorial + coleta de perfil da roleta:** coleta pós-cadastro (`OnboardingComponent`, modal no `MainLayout`) que pergunta **tipo de prova + área preferida** e redireciona à Roleta; **tutorial guiado coach-marks** (`CoachMarksComponent`, spotlight) na 1ª visita à Roleta. Backend: migration **V47** (`preferred_area`, `preferred_exam_type`, `onboarding_completed`, `roleta_tutorial_seen` em `user_preferences`), endpoints `PUT /api/users/me/onboarding` e `POST /api/users/me/roleta-tutorial-seen`. **3 áreas** (`SubjectArea`: LINGUAGENS/HUMANAS/EXATAS via keyword): `TrilhaItem.area` + `getTrilhas` **ordena a área preferida primeiro** (desbloqueio por trilha **intocado**); filtro de Área na roleta (pílulas Todas/Humanas/Exatas/Linguagens, pré-selecionado na preferida, fora do gate Premium; estilo igual ao item ativo do header — escuro no claro, verde neon no escuro).
- **#4 XP/moedas na hora:** `RoletaService.submitAnswer` credita XP + moedas no saldo real **a cada acerto** (finish/abandon não re-creditam); front recarrega o perfil por resposta → header (moedas/XP/nível) atualiza na hora (estilo Duolingo).
- **#9 Evolução da roleta:** `GET /api/roleta/stats` (`RoletaStatsService`, agregação em Java): acurácia por dia, desempenho por área, XP/moedas acumulados, sessões/questões/melhor sequência. Nova **aba "Roleta"** no Perfil (cards + barras por área + gráfico de acurácia ao longo do tempo).
- **#10 Tag de origem:** questões da roleta (autenticada e guest) expõem `origin` ("ENEM 2023" via `exam_type`+ano); selo 📄 no palco durante a partida.
- **#11 Compartilhamento social:** `ShareButtonsComponent` com **ícones** de WhatsApp/Instagram/X/Telegram + copiar (Instagram copia o texto e abre a rede — a plataforma não tem URL de share). Integrado no resumo da roleta e no Perfil (nível/ofensiva).
- Testes: backend **443 → 445** (`SubjectArea`, onboarding, ordenação por área, origem em `PublicRoletaService`/`RoletaService`, `RoletaStatsService`; finish/submit reescritos para crédito por acerto); frontend **204**; builds limpos.

**Entrega anterior (2026-07-06, v0.27.0, branch `feature/alteracoesParaUsuario`):**
- **Landing page pública + Roleta guest (experimente sem login):** nova **landing** na raiz `/` (standalone, sem topbar; header com o mascote sapo, hero, 3 cards de apresentação, CTA "Pronto para começar a evoluir?" e **rodapé com Fale Conosco** funcional via `ContactService`); usuário logado em `/` é redirecionado ao Início. Botão "Começar agora" → **`/roleta-demo`**: amostra da roleta que abre já numa trilha aleatória, joga **10 questões** validadas no servidor e mostra o muro de cadastro. **Progresso persistido no navegador** (localStorage `answer_guest_roleta`) — atualizar a página / ir ao login e voltar **não zera nem permite refazer**; esgotado o limite, cai direto no muro. Backend: `PublicRoletaController`/`PublicRoletaService` (`GET /api/public/roleta/questions` sem gabarito + `POST /api/public/roleta/answer` valida no servidor, stateless, sem XP/moedas/vidas), `/api/public/**` liberado no `SecurityConfig` + rate limit; queries `findPublishedSingleChoiceIds`/`findWithOptionsByIds` (só provas PUBLISHED). `PublicRoletaServiceTest` (6 casos).
- **Desbloqueio da roleta pela trilha de progresso (não mais pelo nível de XP):** `TrailService.reachedPosition(userId)` (maior nó CURRENT/DONE; sem progresso → 1) e `RoletaService.getTrilhas` passou a travar por `reachedPosition < posição` em vez de `userLevel`; a trilha da roleta na posição *i* libera quando a trilha de progresso chega ao nó *i*. Gatilho de avanço mantido (finalizar simulado **ou** roleta). Copy no front: `🔒 Nível X` → `🔒 Etapa X`; "Suba de nível…" → "Avance na trilha de progresso…". Testes: `reachedPosition` (3) + `getTrilhas` remockado.
- **Correções de modo escuro:** menu ativo do header usava `--ink` (some no escuro) → **verde neon `--lime` com brilho `--sh-lime`**; nome da trilha na Roleta (`.tc-name`, único `color: var(--ink)` de texto) clareia para `--text` no dark.
- **Fix de renderização `|t:t|` (bug real):** `|t:t|` é **parágrafo** (`|t:t|Texto.|t:l|`, sem `|/t:t|`) — 579 questões usam a abertura, **0** usam fechamento; o pipe exigia `|/t:t|` e por isso o parágrafo nunca era formado (texto "não tabulava"). `FormatTextPipe` reescrito: `|t:t|` vai até o próximo bloco/fim, absorvendo o `|t:l|` separador (retrocompatível; `|math|` inline não quebra). +5 testes no `format-text.pipe.spec`.
- **Perfil › Configurações:** removida a seção "Outras parametrizações" (nº de questões por roleta, dificuldade padrão e disciplinas por foco).
- Testes: backend **425 → 434** / frontend **199 → 204**; build de produção limpo. *(Antes de tudo: apagadas as 4 provas ENEM do banco a pedido, para re-subir provas de teste TRI.)*

**Entrega anterior (2026-07-02, v0.26.0, branch `feature/fix_time_simulado`):**
- **Encerramento do simulado por tempo (imposição no servidor):** o auto-encerramento no cliente já existia, mas o backend não impunha o prazo. Agora `submitAnswer` **rejeita** respostas após o tempo (400 "Tempo esgotado…", sem gravar) e `resumeAttempt` **auto-encerra** a tentativa cujo prazo venceu enquanto o aluno estava fora (retorna `FINISHED` em vez de reabrir). `finalizeAttempt` extraído (reusado pelo finish normal e pelo automático); helper `timeIsUp` (só provas com duração > 0; tentativa pausada não expira). Front: ao **zerar o cronômetro**, avisa e **finaliza o simulado** (tela de resultado, como o botão "Finalizar"); reabrir uma tentativa já expirada volta à lista (aparece em Concluídos); bloqueia marcar após o tempo. Backend **423 → 425** / frontend **199**.

**Entrega anterior (2026-06-28, v0.24.0, branch `feature/fale_conosco`):**
- **Fale Conosco:** página **pública** `/fale-conosco` (nome, e-mail, tema, mensagem; pré-preenche se logado; links em login/cadastro/perfil) + tela **admin** (Negócio → Fale Conosco) com abas Pendentes/Respondidas e **resposta enviada por e-mail** ao remetente, com badge de pendentes na sidebar. Backend: módulo `contact`, `POST/GET /api/contact*` públicos (rate-limited), `/api/admin/contact-messages` (ADMIN), `EmailProvider.sendContactReply`, migration **V46** `contact_messages`. Backend **423** / frontend **199**. *(ver detalhe na "Fase Extra — Fale Conosco".)*

**Entrega anterior (2026-06-28, v0.23.0, branch `feature/prova_selecao_lingua`):**
- **Seleção de língua estrangeira (ENEM/FUVEST):** flag `exam.hasLanguageSelection` (migration **V45**) marcada no import JSON ou na revisão da prova; no card do simulado o aluno escolhe **inglês ou espanhol** e a tentativa passa a mostrar/contar/corrigir **apenas** as questões neutras + a língua escolhida (a outra some). `POST /api/exams/{id}/attempts` aceita `{ language }`; classificação por `option_text` com fallback (`QuestionLanguageUtil`). Backend **414** / frontend **199**. *(ver detalhe na Fase 7.)*

**Entrega anterior (2026-06-27, v0.22.0, branch `feature/provas_add_on`):**
- **Moderação de questões reportadas (admin):** fila `/admin/conteudo` ganhou detalhe expansível por questão (motivo + comentários dos alunos), **pré-visualização** como o aluno vê, botão **"Corrigir questão"** que abre a revisão da prova destacando a questão, e aba **Histórico** de denúncias resolvidas. Migration **V44** `question_report_resolutions` (auditoria) + `GET /api/admin/reported-questions/{id}` e `/history`. Backend **408 → 411** / frontend **197 → 199**. *(ver detalhe na Fase 7.)*

**Entrega anterior (2026-06-24, v0.21.0, branch `feature/provas_add_on`):**
- **Imagens 100% via R2 (Google Drive removido):** fecha o **[TODO-R2-2]** — removidos `DriveImageService`/`DriveImageController`/`DriveToR2MigrationRunner`, rotas `/api/images/**` do `SecurityConfig`, config `google.drive.*`/`platform.r2.migrate-from-drive` e deps do Drive no `pom.xml`. Imagens servidas só pela CDN do R2; login Google OAuth intacto. Backend **408** verdes. *(ver detalhe na Fase 7.)*

**Entrega anterior (2026-06-24, v0.20.0, branch `feature/provas_add_on`):**
- **Add-on de provas:** (1) **comentário por alternativa** (V43) carregado no import e exibido na revisão do simulado (correta sempre; errada marcada quando erra); (2) nova página admin **"Editar provas"** que lista todas as provas (inclusive seedadas) com busca/filtro e abre o Revisar; (3) nova página admin **"Métricas de provas"** com acessos/usuários distintos/concluídas/% média por prova + gráfico de acessos por dia (7/30/90d). Endpoints `GET /api/admin/provas/exams` e `/api/admin/metrics/**`. Backend **408** / frontend **197**. *(ver detalhe na Fase 7.)*

**Entregas anteriores (2026-06-19, v0.19.0, branch `feature/regras-correcao`):**
- **Correção TRI real do ENEM (Fase 5.1):** motor 3PL + EAP (θ/PSD) + escala `100·θ+500` por área. **COM CSV**: import dos parâmetros dos microdados do INEP (migration **V42** `question_tri_params`, `POST /api/admin/tri/import`) + aba **JSON x TRI ENEM** que cruza prova↔CSV escolhendo o caderno (`CO_PROVA`) pelos gabaritos. **SEM CSV (Fase A)**: estimativa sintética por dificuldade para provas ENEM, com procedência rotulada (calibrado/estimativa/misto). Tela de resultado mostra nota TRI por área. Doc: `docs/CORRECAO_TRI.md`. Testes: backend **404** / frontend **196**.

**Entrega anterior (2026-06-19, v0.18.0, branch `feature/fase7-admin-backend-cupom`):**
- **Denúncia de questões (ponta-a-ponta):** botão "Reportar" no simulado → fila de moderação no admin (`/admin` → Questões reportadas) com Revisar/Remover; migration **V41** `question_reports`. Telas admin Planos/Config já eram reais.
- **Cupom no gateway Asaas:** desconto aplicado no payment link + resgate finalizado no webhook PAYMENT_CONFIRMED (idempotente) — fecha os 2 TODOs de cupom.
- **Dashboard admin (Visão geral) real:** `GET /api/admin/dashboard` com KPIs operacionais (banco) + observabilidade via Micrometer; séries 60min/DAU/logs ao vivo ficam "Em breve" (Fase 9). **Todas as páginas admin agora ligadas ao backend.**
- Testes: backend **376** / frontend **189** verdes; build limpo. *(Anteriores: v0.17.0 upload de imagem R2 na UI + `deleteProva` fix + vidas em minutos V40.)*

**Entregas anteriores (2026-06-17, v0.14.0):**
- **E-mail transacional (Brevo):** `BrevoEmailProvider` (`shared/email/brevo/`) ativa quando `BREVO_API_KEY` existe (dev OU prod); sem chave, segue o `MockEmailProvider`. E-mail de **boas-vindas** movido do cadastro para **após a confirmação** do e-mail. **E-mails da marca ao confirmar compra**: assinatura ativa (`BillingService`, idempotente na transição para ACTIVE) e moedas creditadas (`CoinStoreService`). Config `platform.email.*` (`EmailConfig`); links via `APP_BASE_URL`. Resolve o bloqueador de boot em prod da Fase 9. (`BrevoEmailProviderTest` + ajustes em Auth/Billing/CoinStore.)
- **Revisão completa de provas + múltipla escolha (Fase 7, v0.13.0, merge `feature/admin_question_fix`):** tela de revisão admin com edição de metadados, add/remover questão e alternativa, excluir prova e modal de preview (visão do aluno). Múltipla escolha (`questionType`) de ponta a ponta no simulado (correção por conjunto exato, `selected_option_ids`, migration **V36**); a Roleta bloqueia questões múltiplas.
- **Fase 9 (infra):** scaffolding de Docker/Compose/CI-CD (GitHub Actions) commitado.

**Próximo trabalho:** Correção TRI — **Fase B** (calibração interna E-M a partir de `attempt_answers`) e externalizar limiar/mapa sintético para `app_settings`. Fase 7 — extração automática de PDF e re-seed FUVEST 2026 (cupom no gateway e páginas admin: **concluídos**). Fase 8 — ranking real ✅ + 3 dinâmicas de Desafios ✅ (v0.46–0.48); resta o CRUD admin de metas/`challenges` (roller) e o Asaas avulso para compra de moedas. Fase 9 — provisionar VPS + túnel Cloudflare, **stack de observabilidade (Prometheus/Loki/Grafana + Sentry)** para acender as séries/logs do Dashboard admin, e autenticar o domínio do Brevo (SPF/DKIM/DMARC).

---

## Fase 8 — Gamificação — Plano detalhado (o que precisamos)

**Objetivo:** transformar a base de XP/conquistas/streak em sistema completo: ranking, metas diárias, desafios semanais e desbloqueio automático de conquistas. Começar simples.

**1. Ranking (leaderboard)**
- Backend: `RankingController` + `RankingService`; consulta sobre `user_progress` ordenada por XP (global) e por janela (semana/mês via `exam_attempts`/eventos)
- DTO paginado: posição, nome, avatar, nível, XP, streak; destacar o usuário logado
- Frontend: `modules/ranking` real (hoje placeholder), com abas Global/Semanal e a posição do usuário fixada

**2. Metas diárias + desafios semanais**
- Modelagem nova: `challenges` (code, tipo, escopo DAILY|WEEKLY, meta, recompensa XP/moedas, janela), `user_challenges` (progresso, concluído_em)
- Regras de progresso atualizadas por evento (responder questão, finalizar simulado, acertar X, manter streak); reset por período (job/cron ou cálculo lazy por data)
- Crédito de recompensa idempotente ao completar; frontend `modules/desafios` real (hoje placeholder)

**3. Conquistas dirigidas por evento (motor de regras)**
- As 24 conquistas já estão seedadas; falta o **desbloqueio automático**: um `AchievementEngine` que avalia gatilhos ao finalizar simulado/roleta/atingir streak e grava em `user_achievements` + credita `xp_reward` (idempotente)

**4. Economia de moedas**
- Ganho já existe; falta **gasto** (Loja de Moedas — depende do TODO da Fase 3) e histórico de transações (`coin_transactions`)

**5. Testes**
- Cobertura de ranking, motor de conquistas e progresso de desafios (cenários de borda: reset de período, idempotência de recompensa, empates no ranking)

> Decisões pendentes para a Fase 8: critérios exatos de cada meta/desafio; periodicidade do reset (fuso BR); se o ranking é global ou por turma (futuro TEACHER); se moedas terão sink antes da Loja.

---

## Telas do Handoff — Status Visual

| Tela | Módulo Angular | Redesign |
|---|---|---|
| Topbar | `layout/topbar` | ✅ feito |
| Início (dashboard) | `modules/dashboard` | ✅ feito |
| Simulados (lista) | `modules/simulados` | ✅ feito |
| Simulado em andamento | `modules/simulados` (novo componente) | ✅ feito |
| Roleta de Questões | `modules/roleta` | ✅ feito |
| Desafios | `modules/desafios` (3 dinâmicas + ranking) | ✅ feito (v0.46–0.48) |
| Perfil | `modules/perfil` | ⏳ junto com conclusão Fase 2/3 |
| Loja de Moedas | `modules/planos` ou `modules/loja` | ⏳ junto com Fase 3 completa |
