# Resumo da Sessão — 2026-06-09

## O que foi feito

### Fase Extra — Roleta de Questões (entregue)

**Backend:**
- `RoletaConfig` como `@ConfigurationProperties` com feature flags (`livesGate`, `maxLives`, `adFreq`, `adaptTrigger`, `regenSec`)
- Entidades: `RoletaSession`, `RoletaSessionAnswer`
- Repositórios: `RoletaSessionRepository`, `RoletaSessionAnswerRepository`
- DTOs Java Records: `TrilhaItem`, `TrilhaQuestionsResponse`, `StartSessionResponse`, `SubmitRoletaAnswerResponse`, `FinishRoletaSessionResponse`, `RoletaConfigResponse`
- `RoletaService`: listagem de trilhas por subject, iniciar/retomar sessão, validar resposta, dificuldade adaptativa, XP, vidas, finalizar e abandonar
- `RoletaController`: 7 endpoints em `/api/roleta/**`
- `QuestionRepository`: métodos `findDistinctSubjects`, `countBySubject`, `findBySubjectWithOptions`
- Migration V14: tabelas `roleta_sessions` + `roleta_session_answers`
- Migration V15: campo `lastLoginBonusDate` em `user_progress`

**Frontend:**
- Módulo `modules/roleta/`: model, service, component (ts/html/scss)
- Rota `/roleta` em `app.routes.ts`
- Item "Roleta" no `topbar.component.ts`
- CSS block "ROLETA DE QUESTÕES" em `_answer-theme.scss`
- Mecânicas: dificuldade adaptativa, XP por dificuldade + bônus de ofensiva, moedas, sessão retomável, anúncio intersticial, resumo parcial ao sair

---

### Fase 4 — MVP de Simulados (complementos)

- Dashboard: `subject` populado nas questões (migration V13), `strongSubject` por taxa de acerto real, conquistas vindas do banco, trilha de progresso real, streak funcional
- `DashboardService` + `DashboardResponse` melhorados com dados reais
- Dashboard redesenhado conforme Handoff: banner, trilha SVG, stat-cards, conquistas, fórmula do dia

---

### Fase 5 — Correção e Desempenho (parcial, entregue sem solicitação)

> **Nota:** implementado sem pedido explícito — registrar para referência.

- `AttemptAnswerRepository`: queries `findSubjectStatsByAttemptId` e `sumTimeSpentByAttemptId`
- `FinishAttemptResponse`: campos `subjectPerformance[]`, `avgTimePerQuestionSeconds`, `xpEarned`
- `AttemptService.finishAttempt`: calcula desempenho por matéria e tempo médio
- Frontend: tela de resultado enriquecida (barras por matéria, XP badge, tempo médio)

---

### Regras de terminal (SKILL.md)

Atualizado com:
- Uma janela PowerShell por stack (backend / frontend), sem abrir múltiplas
- `cls` para reexecutar na mesma janela
- Abrir nova janela apenas após 5+ falhas consecutivas
- Matar porta antes de subir se necessário

---

## Bug identificado — Roleta de Questões (não resolvido)

**Sintoma:** ao clicar "Continuar esta trilha" depois de sair de uma sessão, o contador mostra `1/45` (total) em vez de `1/N` (questões restantes).

**Causa raiz suspeita:** as queries `findAllAnsweredQuestionIdsForUserAndTrilha` (JPQL) e `countDistinctQuestionsForUserAndTrilha` (native SQL) em `RoletaSessionAnswerRepository` retornam 0 após o abandono da sessão, mesmo com respostas salvas.

**Hipóteses:**
- Mismatch de encoding do `trilhaId` entre o valor armazenado e o parâmetro da query
- Problema de transação/flush — nova sessão salva antes da query rodar dentro do mesmo `@Transactional`

**Status:** investigação interrompida. Próxima sessão deve continuar a partir das queries no repositório.

---

## Google Login — causa identificada

**Causa:** a redirect URI `http://localhost:4200/auth/google/callback` não está registrada no Google Cloud Console como Authorized Redirect URI.

**Configuração correta (já feita):**
- `GOOGLE_CLIENT_ID` configurado em `backend/.env` e `frontend/src/environments/environment.ts`
- Backend: `GoogleJwtConfig` valida tokens via `https://www.googleapis.com/oauth2/v3/certs`
- Frontend: `google-auth.service.ts` usa implicit flow (`response_type=id_token`)

**Ação necessária (usuário):**
1. Google Cloud Console → APIs & Services → Credentials → OAuth client `286301006950-5dru5stft645cntcu1b06jb6aha4hp3t`
2. Adicionar `http://localhost:4200/auth/google/callback` em Authorized Redirect URIs
3. Se falhar ainda: verificar se o implicit flow está habilitado para o client (Google desativou para apps novos desde 2021)

---

## Próximos passos sugeridos

1. **Corrigir bug da Roleta** — investigar por que as queries retornam 0 após abandono
2. **Google login** — registrar redirect URI no Cloud Console e testar
3. **Fase 5 completa** — ScoreStrategy pattern (estimativa ENEM) + histórico de evolução
4. **Fase 6 completa** — `xpToNextLevel`, `coins`, `lives`, `trackNodes[]`, `achievements[]` com dados reais

---

## Arquivos modificados nesta sessão

**Backend:**
- `config/SecurityConfig.java`
- `config/RoletaConfig.java` (novo)
- `modules/dashboard/DashboardService.java`
- `modules/dashboard/dto/DashboardResponse.java`
- `modules/exams/AttemptService.java`
- `modules/exams/dto/FinishAttemptResponse.java`
- `modules/exams/repository/AttemptAnswerRepository.java`
- `modules/exams/repository/QuestionRepository.java`
- `modules/profile/ProfileService.java`
- `modules/roleta/` (novo — entidade, repositório, service, controller, DTOs)
- `shared/entity/Achievement.java` (novo)
- `shared/entity/TrailNode.java` (novo)
- `shared/entity/UserAchievement.java` (novo)
- `shared/entity/UserTrailProgress.java` (novo)
- `shared/entity/UserProgress.java`
- `shared/repository/AchievementRepository.java` (novo)
- `shared/repository/TrailNodeRepository.java` (novo)
- `shared/repository/UserAchievementRepository.java` (novo)
- `shared/repository/UserTrailProgressRepository.java` (novo)
- `shared/service/` (novo)
- `resources/application.yml`
- `resources/db/migration/V13__populate_question_subjects.sql` (novo)
- `resources/db/migration/V14__create_roleta_sessions.sql` (novo)
- `resources/db/migration/V15__add_login_bonus_date.sql` (novo)

**Frontend:**
- `app/app.routes.ts`
- `app/layout/topbar/topbar.component.ts`
- `app/modules/dashboard/dashboard.component.html`
- `app/modules/dashboard/dashboard.component.ts`
- `app/modules/dashboard/dashboard.model.ts`
- `app/modules/roleta/` (novo)
- `app/modules/simulados/simulado-execucao/simulado-execucao.component.html`
- `app/modules/simulados/simulado-execucao/simulado-execucao.component.scss`
- `app/modules/simulados/simulado-execucao/simulado-execucao.component.ts`
- `app/modules/simulados/simulados.model.ts`
- `styles/_answer-theme.scss`

**Documentação / config:**
- `.claude/rules/PROGRESSO.md`
- `.claude/skills/run/SKILL.md`
- `.claude/settings.local.json`
- `docs/RESUMO_SESSAO_2026-06-09.md` (este arquivo)
