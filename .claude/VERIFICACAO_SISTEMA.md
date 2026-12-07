# Verificação Geral do Sistema
> Gerado em: 2026-06-06 | Atualizado em: 2026-06-15 (pós-Fases 4–8) | Base: `regra de negocio.txt` + estado atual do repositório

## Legenda
- ✅ **Implementado** — funcionalidade pronta (pode ser mock, mas estrutura existe)
- ⚠️ **Parcial** — estrutura iniciada, mas incompleta ou apenas mockada sem persistência real
- ❌ **Faltando** — não existe nada no código ainda
- 🔒 **Planejado** — registrado no Roadmap para fase futura, fora do MVP atual

---

## 1. Roleta de Questões

| Item | Status | Observações |
|------|--------|-------------|
| Mecanismo de perguntas sequenciais (responde → próxima) | ✅ | `RoletaService` + `RoletaController` (7 endpoints `/api/roleta/**`); seleção da próxima questão no front, validação no servidor |
| Forçar questões mais difíceis após vários acertos | ✅ | Dificuldade adaptativa: `adaptTrigger` acertos seguidos → sobe nível (toast) |
| Mecânica de **Vidas** (controle de erros) | ✅ | `HeartsService` — Free perde 1 coração por erro; Premium ilimitado; campo `user_progress.lives` |
| Período de espera ou pagamento após perder todas as vidas | ✅ | Ao zerar → vai para `/planos` com contador regressivo até a recarga; recarga por janela parametrizável + `HeartsRefillJob` |
| Computar acertos como **XP** | ✅ | XP por dificuldade (10/20/30) + bônus de ofensiva, creditado no servidor |
| Resumo de desempenho ao finalizar trilha | ✅ | Tela de resumo (parcial e final) com troféu por faixa, % e conquistas |
| Salvar progresso se usuário fechar sem finalizar | ✅ | Sessão retomável (`GET /api/roleta/sessions/active?trilhaId=X`); abandono credita XP/moedas |
| **AdSense entre respostas** (plano gratuito) | ✅ | Anúncio intersticial a cada `adFreq` respostas (plano Grátis) |
| Suprimir AdSense em plano pago | ✅ | Slot `.ad-rail` some no plano Pago (`.no-ad`) via `PlanFeatureService` |
| Filtros (prova/dificuldade) | ✅ | Premium-only (Free vê upsell); flag `RoletaConfigResponse.filtersPremiumOnly` |

---

## 2. Simulado

| Item | Status | Observações |
|------|--------|-------------|
| Listagem de simulados disponíveis | ✅ | `GET /api/exams` (filtra por status `PUBLISHED`, paginado, `coinCost` por item) |
| Iniciar tentativa de simulado | ✅ | `POST /api/exams/{id}/attempts`; debita moedas no Free (402 sem saldo), grátis Premium |
| Timer da prova (tempo real) | ✅ | Snapshot no servidor (V34: `timer_updated_at` + `timer_running`); **à prova de F5** via `resume`/`pause` |
| Questões completas com enunciado, alternativas, imagens | ✅ | Entidades `Question`/`QuestionOption`/`QuestionAsset`; imagens via tag `\|img\|` (binário em R2 pendente) |
| Quadro de navegação (respondido / atual / faltando) | ✅ | Grade lateral clicável com estados |
| Enviar resposta por questão | ✅ | `POST /api/attempts/{id}/answers` |
| Finalizar tentativa | ✅ | `POST /api/attempts/{id}/finish` |
| Resultado final com métricas (acertos, erros, %) | ✅ | Tela de resultado: barras por matéria, tempo médio, XP, bloco ENEM (faixa, coerência, breakdown) |
| Histórico de simulados realizados | ✅ | `GET /api/attempts` + entidade `ExamAttempt` persistida |
| Suporte a imagens via CDN (Cloudflare R2) | ⚠️ | Referenciadas no statement (`\|img\|CODE.jpg\|`); armazenamento binário em R2 **pendente** |
| Suporte a fórmulas matemáticas (MathJax) | ✅ | MathJax 3 integrado + `typesetPromise` |

---

## 3. Gamificação

### 3.1 Vidas
| Item | Status | Observações |
|------|--------|-------------|
| Campo `vidas` no perfil do usuário | ✅ | `user_progress.lives` + `livesMax` (de `RoletaConfig.maxLives`) |
| Consumir vida ao errar questão | ✅ | `HeartsService` (Free, na Roleta) |
| Recuperar vida com tempo parametrizável | ✅ | Refill por janela configurável (refill preguiçoso na leitura) + `HeartsRefillJob` (`@Scheduled`, fuso BR) |
| Micro-transação para comprar mais vidas | ⚠️ | Admin pode conceder vidas (`/api/admin/users/grant`); compra avulsa pelo usuário não exposta |
| Período sem consumir vida (plano pago) | ✅ | Premium tem vidas ilimitadas |
| Log de transação de vidas (extrato) | ⚠️ | Estado em `user_progress` + `hearts_reset_at`; ledger dedicado de vidas não existe (há ledger de moedas) |

### 3.2 XP
| Item | Status | Observações |
|------|--------|-------------|
| Campo `xp` no perfil do usuário | ✅ | `UserProfileResponse` e `UserProgress` |
| Campo `level` no perfil | ✅ | Curva única via `XpService` (`xpToNextLevel`/`levelThreshold`) |
| Ganhar XP ao acertar questão | ✅ | Roleta credita XP por dificuldade |
| Bônus XP por dias consecutivos (streak) | ✅ | Bônus de ofensiva na roleta + streak funcional |
| XP por conquistar troféu | ✅ | `AchievementEngine` credita `xp_reward` ao desbloquear (idempotente) |
| XP por realizar simulados | ✅ | `finishAttempt` calcula e credita XP |
| Tabela de XP por evento | ✅ | Parâmetros editáveis em runtime (`app_settings`) com editor no Admin |
| Log de transação de XP (extrato) | ⚠️ | XP agregado em `user_progress`; ledger de XP dedicado não existe (planejado p/ ranking semanal) |

### 3.3 Moedas
| Item | Status | Observações |
|------|--------|-------------|
| Campo `moedas` no perfil | ✅ | `user_progress.coins` (saldo em cache) |
| Ganhar moedas por condições (cashback) | ✅ | Acertos na roleta (× configurável) + login diário; via `CoinService` |
| Comprar vidas com moedas | ⚠️ | Economia pronta (`CoinService` débito atômico); produto "vidas" não exposto |
| Comprar realização de simulados com moedas | ✅ | Iniciar simulado debita custo configurável (Free) |
| Micro-transação para adquirir moedas | ✅ | Loja de moedas (`coin_packages`, `GET /api/coin-packages`, `POST /api/billing/coins/checkout`); local credita na hora, Asaas avulso pendente p/ produção |
| Log de transação de moedas (extrato) | ✅ | Ledger imutável `coin_transactions` (V30) |

### 3.4 Double Check / Segurança de Transações
| Item | Status | Observações |
|------|--------|-------------|
| Log de extrato (arquivo .log) para XP/Vidas/Moedas | ⚠️ | Moedas têm ledger no banco; arquivo `.log` dedicado não existe |
| Tabela de transações no banco para XP/Vidas/Moedas | ⚠️ | `coin_transactions` (moedas) ✅; XP/Vidas ainda só em `user_progress` |

---

## 4. AdSense

| Item | Status | Observações |
|------|--------|-------------|
| Anúncios durante respostas da roleta (plano free) | ✅ | Intersticial a cada `adFreq` respostas + slot lateral `.ad-rail` |
| Sem anúncios no plano pago | ✅ | `PlanFeatureService.showsAds()` + `.no-ad` |
| Anúncio adaptado para desktop (área maior) | ⚠️ | Slot lateral responsivo; criativo real do AdSense não plugado |
| Anúncio adaptado para mobile | ⚠️ | Layout responsivo existe; integração real do AdSense pendente |
| Configuração do Google AdSense | ❌ | Conta/script AdSense real não integrado (slots são placeholders por plano) |

---

## 5. Pagamento de Planos

| Item | Status | Observações |
|------|--------|-------------|
| Listagem de planos (`GET /api/plans`) | ✅ | Free, Premium Mensal, Premium Anual |
| Tela de planos no frontend | ✅ | `PlanoComponent` (cards, destaque, assinatura atual, cancelamento) |
| Criar checkout (`POST /api/billing/checkout`) | ✅ | Asaas (payment links recorrentes) em **sandbox**; sem chave volta ao Mock |
| Integração com gateway real (Asaas) | ⚠️ | Sandbox funcional; chaves de **produção** + URL fixa do webhook pendentes (Fase 10) |
| Compra avulsa de vidas | ❌ | Sem produto específico |
| Webhook de pagamento confirmado | ✅ | `POST /api/billing/webhook/asaas` (token + verificação timing-safe); tradutor de eventos → ciclo de vida |
| Controle de assinatura ativa/cancelada | ✅ | Tabela `subscriptions` é fonte de verdade pós-webhook; `GET /api/billing/subscription` |
| Controle de acesso por plano (features) | ✅ | `PlanFeatureService` + `PlanResolverService.isPremium` (backend e frontend) |
| Loja de moedas | ✅ | Pacotes reais + compra (local credita na hora; Asaas avulso pendente) |
| Painel admin de economia | ✅ | Preço/ativo por plano e pacotes (`/api/admin/plans`, `/api/admin/coin-packages`) |

---

## 6. Ranking

| Item | Status | Observações |
|------|--------|-------------|
| Ranking por trilha | ❌ | Sem backend |
| Ranking geral | ⚠️ | `ranking.component.ts` é **placeholder**; sem `RankingController`/serviço |
| Top usuários + posição do usuário atual | ❌ | Não implementado |
| Penalizar inatividade no ranking | ❌ | Sem lógica |
| Ranking baseado em XP + atividade | ❌ | Planejado: XP ledger + janelas semana/mês; desempate por moedas (Fase 8 cont.) |

---

## 7. Histórico do Usuário

| Item | Status | Observações |
|------|--------|-------------|
| Histórico de respostas | ✅ | Entidade `AttemptAnswer` persistida + `GET /api/attempts/{id}/answers` |
| Histórico de acessos | ❌ | Sem log de acesso dedicado |
| Histórico de simulados realizados | ✅ | `ExamAttempt` + `GET /api/attempts` |
| XP total e histórico de XP | ⚠️ | Total real em `user_progress`; histórico por evento (ledger) pendente |
| Moedas e histórico de moedas | ✅ | Saldo + ledger `coin_transactions` |
| Vidas e histórico de vidas | ⚠️ | Estado atual + `hearts_reset_at`; histórico dedicado não existe |
| Plano atual e histórico de planos | ⚠️ | Plano atual via `subscriptions`; histórico completo de planos não exposto |
| Quantidade de simulados realizados | ✅ | `Summary.completedAttempts` real |
| Monitoramento de evolução diária | ✅ | `GET /api/dashboard/performance-history` (agrupado por dia, fuso BR) + gráfico no Perfil |

---

## 8. Conquistas (Troféus)

| Item | Status | Observações |
|------|--------|-------------|
| Estrutura de achievements no banco | ✅ | Entidades `achievements`/`user_achievements` (seed) |
| Exibição de conquistas no dashboard/perfil | ✅ | Dados reais; card de medalhas com scroll + hover gamificado |
| Desbloqueio automático por evento | ✅ | `AchievementEngine` (finalizar simulado / roleta / cada resposta), idempotente |
| Celebração animada no desbloqueio | ✅ | `AchievementCelebrationComponent` (~2,5s, carrossel quando várias) |
| Gatilho: "Preciso de ajuda" (X erros consecutivos) | ✅ | 5 erros seguidos (V33: `wrong_streak`) |
| Gatilho: "Gênio" (X acertos consecutivos) | ✅ | 20 acertos seguidos (V33: `correct_streak`) |
| Gatilho: "Descansar pra quê" (login fim de semana) | ❌ | Diferido (por horário/fim de semana) |
| Gatilho: "Rei da madrugada" (logado X horas à noite) | ❌ | Diferido (por horário) |
| Conquistas secretas | ❌ | Não implementadas |
| XP de recompensa por conquista | ✅ | Creditado pelo engine |
| Conquistas por dias consecutivos (streak) | ✅ | Consistente (7 — corrige bug `streak_7`→`consistente`), Streak 30 |
| Conquistas por simulados concluídos | ✅ | Decolagem (3), Maratonista (5 em 7 dias) |
| "Maratonista" (5 simulados em 1 semana) | ✅ | |
| "Perfeccionista" (100% em um simulado) | ✅ | + Precisão 95% |
| "Explorador" (estudou todas as áreas do ENEM) | ✅ | Todas as matérias |
| "Consistente" (streak de 7 dias) | ✅ | |
| "Velocista" (respondeu X questões em menos de 30s cada) | ✅ | 50 respostas <30s |
| "Incansável" (mais de 1000 questões respondidas) | ✅ | |
| Conquistas diferidas (por matéria/ano/horário) | 🔒 | Biologia/Física/Bhaskara, trilhas nomeadas, ENEM por ano, madrugada/fim de semana |

---

## 9. Mecanismo de Formatação de Questões

| Item | Status | Observações |
|------|--------|-------------|
| Parser de tags de tamanho/estilo | ✅ | `FormatTextPipe` (`shared/pipes/format-text.pipe.ts`) com testes |
| Parser de negrito/itálico/sublinhado | ✅ | Suportado no pipe |
| Parser de quebra de linha | ✅ | Suportado |
| Parser de título/legenda/tabulação | ✅ | Suportado |
| Parser de imagens `\|img\| link \|img\|` | ✅ | Renderizado no front (binário em R2 pendente) |
| Parser de fórmulas (MathJax) | ✅ | MathJax 3 + `typesetPromise` |
| Renderização no frontend dessas tags | ✅ | Aplicado em roleta/simulado |
| Armazenamento padronizado no banco | ✅ | Entidade `Question` com `statement` padronizado |

---

## 10. Usuário

| Item | Status | Observações |
|------|--------|-------------|
| Cadastro de usuário | ✅ | `POST /api/auth/register` |
| Login | ✅ | `POST /api/auth/login` (+ Google OAuth) |
| Logout | ✅ | Frontend limpa token; refresh tokens revogáveis |
| Refresh token | ✅ | `POST /api/auth/refresh` (rotação) |
| Recuperação de senha | ✅ | `forgot-password` + `reset-password` (revoga refresh tokens) |
| Confirmação de e-mail | ✅ | `confirm-email` + reenvio |
| Reenvio de confirmação | ✅ | `resend-confirmation` |
| Log de atividade do usuário (tabela) | ❌ | Sem entidade de log de atividade |
| Log de atividade do usuário (.log) | ⚠️ | Logs estruturados (Logstash) existem; log de atividade por usuário não dedicado |
| XP do usuário | ✅ | Cálculo real via `XpService` |
| Level do usuário | ✅ | Backend é fonte de verdade (`xpToNextLevel`/`levelThreshold`) |
| Log de pagamentos (tabela) | ✅ | `subscriptions` + ledger `coin_transactions`; eventos de billing |
| Log de pagamentos (.log) | ⚠️ | Eventos logados sem dados sensíveis; arquivo dedicado não há |
| Monitoramento de evolução / atividade diária | ✅ | Dashboard + histórico reais |
| Tela de perfil | ✅ | `PerfilComponent` (Visão geral · Evolução · Configurações) |
| Alterar senha | ✅ | `PATCH /api/users/me/password` + UI |
| Alterar e-mail | ✅ | Fluxo seguro com confirmação (`confirmEmailChange` revalida disponibilidade) |
| Avatar | ✅ | Galeria de templates + upload validado (magic bytes, 1MB); blob autenticado |
| Preferências | ✅ | Notificações, modo escuro, nº questões, dificuldade padrão, foco (`/api/users/me/preferences`) |

---

## 11. Cálculo de Dificuldade da Questão

| Item | Status | Observações |
|------|--------|-------------|
| Campo `difficulty` na entidade Question | ✅ | `EASY/MEDIUM/HARD` |
| Processo batch para recalcular dificuldade | ❌ | Não implementado (dificuldade vem do upload/seed) |
| % de acerto por questão como métrica de dificuldade | ❌ | `AttemptAnswer` permite agregar, mas o batch não existe |
| Agendamento do batch (ex: diário) | ❌ | `@Scheduled` usado p/ recarga de vidas, não p/ dificuldade |
| Dificuldade adaptativa em tempo real (roleta) | ✅ | Sobe de nível após N acertos seguidos |

---

## 12. Fundação Técnica (Fase 1 do Roadmap)

| Item | Status | Observações |
|------|--------|-------------|
| Java 21 + Spring Boot 3 | ✅ | |
| Arquitetura modular | ✅ | auth, dashboard, profile, plans, billing, exams, roleta, admin, shared |
| Spring Security + JWT | ✅ | + Google OAuth |
| Swagger / OpenAPI | ✅ | `OpenApiConfig` |
| Validações (Bean Validation) | ✅ | |
| Tratamento global de exceções | ✅ | `GlobalExceptionHandler` |
| Java Records para contratos | ✅ | |
| CORS com domínios explícitos | ✅ | `SecurityConfig` |
| Headers de segurança (HSTS, CSP, X-Frame-Options, Referrer-Policy) | ✅ | `SecurityConfig` (CSP/HSTS completos refinados p/ Fase 10) |
| Rate limiting por IP nos endpoints de auth | ✅ | `RateLimitFilter` (Bucket4j) |
| Hash de tokens de reset/confirmação | ✅ | `TokenHasher` SHA-256 |
| Data seeder de roles | ✅ | STUDENT/ADMIN/TEACHER/CONTENT_REVIEWER |
| Profiles dev / test / prod | ✅ | dev/prod Neon; test H2 in-memory |
| Camada preparada para PostgreSQL | ✅ | Neon via Flyway + HikariCP |
| **Migrations Flyway criadas** | ✅ | **V1 a V34 aplicadas automaticamente** |
| Angular standalone components + Signals | ✅ | |
| Lazy loading nas rotas | ✅ | |
| Guards e interceptors | ✅ | `auth.guard` + `adminGuard` + `jwt.interceptor` |
| Layout base (topbar) | ✅ | Topbar gamificada (redesign aplicado) |
| Design System | ✅ | "Energetic Premium" (`docs/Answer-Design-System.md`), 4 temas + modo escuro |
| TailwindCSS + Angular Material | ✅ | |
| MathJax preparado | ✅ | MathJax 3 |
| Lucide / ícones | ✅ | + animações Lottie autorais |
| Área Admin (`/admin`) | ✅ | Shell próprio, `adminGuard` + `@PreAuthorize`; Provas e Economia ligadas ao backend |

---

## Resumo Executivo

> Última atualização: 2026-06-15 (pós-Fases 4, 5, 6, 7 e 8)

| Área | Implementado | Parcial | Faltando |
|------|-------------|---------|---------|
| Autenticação completa | 10 | 0 | 0 |
| Simulados / Roleta | 20 | 1 | 0 |
| Gamificação (vidas/XP/moedas) | 16 | 6 | 1 |
| Conquistas | 14 | 0 | 4 |
| Ranking | 0 | 1 | 4 |
| Pagamentos | 8 | 1 | 1 |
| AdSense | 2 | 2 | 1 |
| Histórico do usuário | 5 | 4 | 1 |
| Formatação de questões | 8 | 0 | 0 |
| Banco de dados (migrations) | 1 | 0 | 0 |
| Cálculo de dificuldade | 2 | 0 | 3 |
| Fundação técnica | 22 | 0 | 0 |

---

## Próximos Passos Prioritários (ordem sugerida)

1. **Ranking real** (global/semanal/mensal) — `RankingController` + serviço sobre XP/atividade; desempate por moedas; substituir o placeholder do front
2. **Desafios / metas** (diárias e semanais) — modelagem `challenges`/`user_challenges` + reset por período + tela real
3. **Imagens das questões no Cloudflare R2** — armazenamento binário (hoje só referenciadas no statement)
4. **Asaas em produção** — chaves reais + URL fixa do webhook + compra avulsa de moedas no gateway
5. **Extração automática de PDF** no upload (hoje `REVIEW_REQUIRED` manual) e re-seed da FUVEST 2026
6. **Conquistas diferidas** — por matéria, por ano (ENEM), por horário (madrugada/fim de semana) e secretas
7. **Batch de recálculo de dificuldade** por % de acerto (`@Scheduled` diário)
8. **Integração real do Google AdSense** (criativos por dispositivo) — slots por plano já prontos
9. **Ledger de XP/Vidas** (extrato dedicado) e logs de atividade/pagamento por usuário
10. **Páginas admin restantes** (Usuários/Cupons/Conteúdo/Dashboard) — ligar ao backend (em mock)
11. **Hardening final + deploy** (Fase 10): CSP/HSTS completos, Cloudflare WAF/Turnstile, observabilidade
