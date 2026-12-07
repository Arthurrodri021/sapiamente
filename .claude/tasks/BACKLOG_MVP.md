# Backlog do MVP

## Prioridade 0 - Fundação

- [x] Definir estrutura limpa do projeto.
- [x] Criar backend Spring Boot. *(Java 21 + Spring Boot 3.4.1)*
- [x] Criar frontend Angular. *(Angular 21, standalone components, Signals)*
- [x] Configurar Swagger/OpenAPI. *(springdoc 2.7.0)*
- [x] Configurar autenticação JWT. *(jjwt 0.12.6, JwtService, JwtAuthenticationFilter)*
- [x] Configurar tratamento global de erros. *(GlobalExceptionHandler + ErrorResponse Record)*
- [x] Configurar CORS. *(SecurityConfig, domínios via env)*
- [x] Criar ambiente local. *(application-dev.yml, .env.example, profiles dev/test/prod)*
- [x] Criar documentação de execução. *(README.md com endpoints, rotas, arquitetura, instruções de execução)*
- [x] Configurar stack de banco de dados. *(spring-data-jpa, driver postgresql, flyway-core, H2 para testes, spring-dotenv para .env local)*
- [x] Configurar datasource por perfil. *(dev/prod via DATASOURCE_URL/USERNAME/PASSWORD; test via H2 in-memory; HikariCP com parâmetros ajustados para Neon serverless)*
- [x] Criar estrutura de migrations Flyway. *(pasta db/migration criada; baseline-on-migrate ativo; convenção V{n}__{descricao}.sql)*
- [x] Documentar setup do banco. *(.claude/rules/DATABASE_SETUP.md — connection string, perfis, Flyway, HikariCP, troubleshooting)*
- [x] Data seeder de roles. *(DataSeeder.java — semeia STUDENT/ADMIN/TEACHER/CONTENT_REVIEWER na inicialização via ApplicationReadyEvent)*
- [x] Rate limiting nos endpoints de auth. *(RateLimitFilter.java com Bucket4j — login:5/min, register:3/min, forgot-password:3/min, reset-password:10/min por IP)*
- [x] Hash de tokens de reset e confirmação. *(TokenHasher.java SHA-256 — token plano enviado ao usuário, apenas hash armazenado nos stores)*
- [x] MathJax preparado no frontend. *(CDN MathJax 3 no index.html, typeset manual, suporte a inline $ e display $$)*

## Prioridade 1 - Auth

- [x] Cadastro de usuário. *(POST /api/auth/register + tela de registro Angular)*
- [x] Login. *(POST /api/auth/login + tela de login Angular)*
- [x] Logout no frontend. *(auth.service.logout() limpa localStorage)*
- [x] Refresh token. *(POST /api/auth/refresh + auto-refresh no JWT interceptor)*
- [x] Recuperação de senha. *(POST /api/auth/forgot-password + reset-password; telas forgot-password e reset-password Angular; PasswordResetTokenStore in-memory; EmailProvider mockado)*
- [x] Confirmação de e-mail. *(GET /api/auth/confirm-email + resend; tela confirm-email Angular; EmailConfirmationStore in-memory)*
- [x] Roles. *(STUDENT, ADMIN, CONTENT_REVIEWER, TEACHER definidas)*
- [x] Guards no Angular. *(auth.guard.ts — redireciona para /auth/login)*
- [x] Interceptor JWT. *(jwt.interceptor.ts — Bearer token + retry em 401)*
- [x] Tela de perfil básico. *(PerfilComponent completo: avatar, stats XP/nível/streak, XP bar, edição de nome, card de upgrade)*
- [x] Alterar senha. *(PATCH /api/users/me/password — valida senha atual, codifica nova, envia e-mail de notificação, rejeita senha igual à atual)*
- [ ] Alterar e-mail. *(PATCH /api/users/me/email — requer confirmação no novo endereço; fluxo complexo, depende de banco persistido)*
- [ ] Notificação de login suspeito. *(sendLoginAlert existe mas nunca chamada — depende de persistência de IPs anteriores no banco)*
- [ ] Criar entidade e migration de usuários. *(JPA já existe; migration SQL para Neon — depende de modelagem do banco)*
- [ ] Criar entidade e migration de roles. *(user_roles; substituir roles fixas por persistência real)*
- [ ] Migrar PasswordResetTokenStore para banco. *(tokens de reset persistidos em tabela; expiração controlada por query)*
- [ ] Migrar EmailConfirmationStore para banco. *(tokens de confirmação persistidos em tabela; expiração controlada por query)*
- [ ] Migrar refresh tokens para banco. *(persistência + rotação + revogação real; atualmente stateless)*

## Prioridade 2 - Planos e acesso

- [x] Modelo de plano gratuito. *(PlansService: plano "free" com features definidas)*
- [x] Modelo de plano premium. *(PlansService: premium-monthly + premium-annual)*
- [x] Tela de planos. *(PlanosComponent: cards por plano, destaque "mais popular", checkout)*
- [x] Controle de feature por plano. *(PlanFeatureService no backend + frontend — showsAds, hasFullHistory, etc.)*
- [x] Abstração `PaymentProvider`. *(interface PaymentProvider com createCheckout, getSubscriptionStatus, cancelSubscription, handleWebhook)*
- [ ] Integração inicial com Asaas ou gateway escolhido. *(estrutura pronta; AsaasPaymentProvider a implementar quando gateway for escolhido)*
- [x] Webhook de pagamento. *(POST /api/billing/webhook + BillingController + BillingService estruturado)*
- [x] Status de assinatura. *(GET /api/billing/subscription + SubscriptionStatusResponse)*
- [x] Remoção de anúncios para premium. *(slot de anúncio no dashboard condicional ao plano gratuito via isFreePlan())*

## Prioridade 3 - Dashboard inicial

- [x] Layout principal. *(MainLayoutComponent — navbar topo + router-outlet)*
- [x] Sidebar. *(substituída por navbar horizontal topo conforme mockups — decisão de design)*
- [x] Topbar. *(navbar gamificada: logo navy + tabs + XP bar + badge MOEDAS + nível)*
- [x] Cards de progresso. *(Featured card ENEM, Resumo de Desempenho, Trilha de Progresso)*
- [x] Streak. *(card Ofensiva Atual com ícones 🔥 e contador de dias)*
- [x] XP. *(barra XP na navbar + total XP exibido)*
- [x] Últimos simulados. *(trilha de progresso com nós por matéria)*
- [x] Recomendação mockada. *(card IA Adaptativa com placeholder)*
- [x] Espaço discreto para anúncios no plano gratuito. *(ad-slot no final do dashboard, visível só para plano FREE)*

## Prioridade 4 - Simulados

- [ ] Listar simulados.
- [ ] Filtrar por tipo de prova.
- [ ] Iniciar tentativa.
- [ ] Renderizar questão.
- [ ] Renderizar alternativas.
- [ ] Salvar resposta.
- [ ] Navegar entre questões.
- [ ] Finalizar tentativa.
- [ ] Exibir resultado.
- [ ] Exibir histórico básico.

## Prioridade 5 - Questões com mídia e fórmulas

- [ ] Suporte a imagem por URL.
- [ ] Lazy loading de imagem.
- [ ] Placeholder de imagem quebrada.
- [ ] Suporte a MathJax.
- [ ] Renderizar apenas a questão atual.
- [ ] Sanitização de conteúdo.

## Prioridade 6 - Correção

- [ ] Correção simples.
- [ ] Correção ponderada.
- [ ] Correção ENEM aproximada.
- [ ] Resultado por área.
- [ ] Coerência por dificuldade.
- [ ] Aviso de nota estimada, não oficial.

## Prioridade 7 - Upload

- [ ] Endpoint de upload.
- [ ] Validação de arquivo.
- [ ] Processamento assíncrono ou status de processamento.
- [ ] Extração inicial de questões.
- [ ] Extração de imagens.
- [ ] Upload para storage.
- [ ] Tela de revisão.
- [ ] Publicação.

## Prioridade 8 - Admin preparado

- [ ] Role `ADMIN`.
- [ ] Role `CONTENT_REVIEWER`.
- [ ] Rotas protegidas.
- [ ] Tela simples de uploads.
- [ ] Tela simples de revisão.
- [ ] Log de ações administrativas.

## Prioridade 9 - Observabilidade

- [ ] Sentry frontend.
- [ ] Actuator backend.
- [ ] Healthcheck.
- [ ] Logs estruturados.
- [ ] Trace ID.
- [ ] Página de erro amigável.

## Prioridade 10 - Deploy

- [ ] Dockerfile backend.
- [ ] Docker Compose local.
- [ ] Build Angular.
- [ ] Deploy frontend Cloudflare Pages.
- [ ] Deploy backend VPS.
- [ ] Conectar ao Neon PostgreSQL. *(infraestrutura de código pronta; falta criar projeto no Neon, preencher .env e aplicar migrations)*
- [ ] Configuração Cloudflare R2.
- [ ] GitHub Actions.

## Prioridade 11 - App Mobile Flutter (pós-MVP web)

- [ ] Setup Flutter com Clean Architecture.
- [ ] Autenticação (login, cadastro, JWT, refresh, logout).
- [ ] Interceptor HTTP com renovação de token.
- [ ] Dashboard mobile.
- [ ] Listagem e filtro de simulados.
- [ ] Tela de questão com imagem (CDN) e fórmulas (flutter_math_fork).
- [ ] Navegação entre questões.
- [ ] Envio de respostas e finalização de tentativa.
- [ ] Tela de resultado e histórico.
- [ ] Tela de perfil.
- [ ] Gamificação (XP, streak, nível, conquistas).
- [ ] Notificações push (streak, metas diárias).
- [ ] Tela de planos e upgrade.
- [ ] Tema claro e escuro.
- [ ] Sentry no app.
- [ ] Build Android (Play Store) e iOS (App Store).

## Fora do MVP

- [ ] Tutor IA real.
- [ ] Correção de redação.
- [ ] Treinamento de modelo próprio.
- [ ] Turmas de professor.
- [ ] Ranking em tempo real.
- [ ] PWA offline completo.
- [ ] Modo offline completo no app.
- [ ] Biometria no app.
- [ ] Widget de streak na home screen do celular.
- [ ] Microserviços.
- [ ] Kubernetes.
