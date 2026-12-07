# Plataforma de Simulados — Guia de Execução

> **Versão:** 1.46.0 · **Última atualização:** 2026-12-01

> **Versionamento (a partir da 1.0.0):** a série é **1.x.x**. Cada commit incrementa o *minor* (1.0.0 → 1.1.0 → 1.2.0…), com *patch* zerado; o *major* só muda por decisão explícita (quebra de contrato). Fonte da versão: `backend/pom.xml`, `frontend/package.json` e este README.
>
> **1.0.0 (2026-10-02):** marco inicial estável. Inclui salvar questão sem alternativa correta no admin (questão anulada).

## 🚀 Produção (Sapiamente)

Ambiente público **no ar** desde 2026-07-19:

| | URL |
|---|---|
| App | **https://sapiamente.com** |
| API | **https://api.sapiamente.com** |
| Imagens (CDN) | https://cdn.sapiamente.com |

Infra: frontend em **Cloudflare Workers**, backend em **Docker na VPS Hostinger** (via **Cloudflare
Tunnel**), banco **Neon (sa-east-1/SP)**, imagens **R2**, e-mail **Brevo**. Pagamento em **soft-launch
grátis** (sem cobrança). Status completo e pendências (CI/CD automático, Asaas, observabilidade):
**`docs/DEPLOY_PRODUCAO.md`**. Fluxo de deploy do dia a dia: **`docs/FLUXO_DEPLOY_DEV_PROD.md`**.

## Pré-requisitos

- Java 21+
- Maven 3.9+
- Node.js 20+ e npm
- PostgreSQL 16+ rodando localmente (ou Neon em produção)

---

## Configuração do banco de dados

### 1. Criar o banco

```sql
CREATE DATABASE answer_db;
```

### 2. Aplicar o schema

Execute o script consolidado no banco recém-criado:

```bash
psql -U postgres -d answer_db -f db/SCRIPT_BD_TESTADO.sql
```

Isso cria as tabelas, índices, seeds de roles, planos, conquistas e nós de trilha.

### 3. Importar questões (opcional)

Scripts de dados ficam em `backend/scripts/data/` e são executados separadamente do Flyway (dados não são migrations de estrutura):

```bash
# ENEM 2025 (legado — schema antigo)
psql -U postgres -d answer_db -f db/import_inserts.sql
```

O script é idempotente — pode ser executado múltiplas vezes sem duplicar dados.

> **FUVEST 2026 — Fase 1:** o script de seed (`backend/scripts/data/fuvest2026_fase1.sql`) e a migration de dados `V22__import_fuvest_2026_fase1.sql` **foram perdidos** (não estão no git nem no disco). Os dados seguem no banco local, mas um banco novo não terá a FUVEST. O re-seed será feito via **upload do JSON na área admin** (`/admin/provas`) assim que o arquivo for fornecido.

> **Atenção com tipos enum:** o banco usa `VARCHAR` nas colunas de status, billing_cycle, language e question_type — não `CREATE TYPE ... AS ENUM`. O Hibernate não é compatível com tipos enum customizados do PostgreSQL via JDBC preparado.

---

## Backend (Spring Boot)

### Variáveis de ambiente

Copie `.env.example` para `backend/.env` e preencha:

```env
DATASOURCE_URL=jdbc:postgresql://localhost:5432/answer_db
DATASOURCE_USERNAME=postgres
DATASOURCE_PASSWORD=sua_senha
JWT_SECRET=chave_base64_minimo_256_bits
GOOGLE_CLIENT_ID=seu_google_client_id.apps.googleusercontent.com
CORS_ALLOWED_ORIGINS=http://localhost:4200
SPRING_PROFILES_ACTIVE=dev

# Imagens das questões via Cloudflare R2 (opcional em dev)
R2_ACCOUNT_ID=seu_account_id
R2_ACCESS_KEY_ID=sua_access_key
R2_SECRET_ACCESS_KEY=sua_secret_key
R2_BUCKET=answer-questions
R2_PUBLIC_BASE_URL=https://cdn.seudominio
```

Para gerar um JWT_SECRET seguro:

```bash
openssl rand -base64 64
```

Para obter o `GOOGLE_CLIENT_ID`, acesse [console.cloud.google.com](https://console.cloud.google.com) → APIs & Services → Credentials → OAuth 2.0 Client ID (Web application).
Adicione `http://localhost:4200` em **Authorized JavaScript origins** e `http://localhost:4200/auth/google/callback` em **Authorized redirect URIs**.

### Configurar imagens das questões (Cloudflare R2)

As questões podem conter a tag `|img|CODIGO|/img|` no enunciado. As imagens ficam no **Cloudflare R2** (bucket S3-compatível) e são servidas pela CDN pública; o frontend resolve a tag por convenção para `${R2_PUBLIC_BASE_URL}/questions/CODIGO.jpg`.

1. Crie um bucket R2 no [dashboard da Cloudflare](https://dash.cloudflare.com) → R2
2. Gere um token de API R2 com permissão **Object Read & Write** e copie `Account ID`, `Access Key ID` e `Secret Access Key`
3. Conecte um domínio custom/CDN público ao bucket (ou use a URL `r2.dev` em dev)
4. Preencha `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET` e `R2_PUBLIC_BASE_URL` no `.env`

> As chaves R2 nunca devem ser commitadas/logadas — o `.env` está no `.gitignore`.
> Se as variáveis não estiverem configuradas, o storage fica desativado (no-op) e o backend sobe normalmente — questões sem imagem continuam funcionando.

### Rodar em modo dev

```bash
cd backend
mvn spring-boot:run
```

Sobe em **http://localhost:8080**

O perfil `dev`:
- Conecta ao PostgreSQL via `.env`
- Flyway ativo — aplica migrations automaticamente ao subir (V1 a V69)
- `ignore-migration-patterns: "*:missing"` — ignora migrations aplicadas sem arquivo local (scripts de dados aplicados manualmente)
- `ddl-auto: validate` — Hibernate valida o schema, não altera
- Virtual Threads habilitados (`spring.threads.virtual.enabled: true`)
- `MockEmailProvider`: links de confirmação e reset são logados no console, não enviados por e-mail

### Endpoints disponíveis

#### Autenticação

| Método | Rota                                    | Auth | Descrição                        |
|--------|-----------------------------------------|------|----------------------------------|
| POST   | /api/auth/register                      | Não  | Cadastro                         |
| POST   | /api/auth/login                         | Não  | Login                            |
| POST   | /api/auth/refresh                       | Não  | Renovar access token             |
| POST   | /api/auth/forgot-password               | Não  | Solicitar recuperação de senha   |
| POST   | /api/auth/reset-password                | Não  | Redefinir senha                  |
| GET    | /api/auth/confirm-email?token=xxx       | Não  | Confirmar e-mail → retorna JWT   |
| POST   | /api/auth/resend-confirmation           | Não  | Reenviar e-mail de confirmação   |
| POST   | /api/auth/google                        | Não  | Login/cadastro via Google OAuth  |

#### Perfil e dashboard

| Método | Rota                                    | Auth | Descrição                        |
|--------|-----------------------------------------|------|----------------------------------|
| GET    | /api/users/me                           | Sim  | Perfil do usuário                |
| PATCH  | /api/users/me                           | Sim  | Atualizar nome                   |
| PATCH  | /api/users/me/password                  | Sim  | Alterar senha                    |
| POST   | /api/users/me/email-change-request      | Sim  | Solicitar alteração de e-mail    |
| POST   | /api/users/me/email-change-confirm      | Não  | Confirmar novo e-mail via token  |
| PUT    | /api/users/me/onboarding                | Sim  | Coleta de perfil (área + tipo de prova preferidos) |
| POST   | /api/users/me/roleta-tutorial-seen      | Sim  | Marca o tutorial guiado da roleta como visto |
| PUT    | /api/users/me/section                   | Sim  | Troca a seção/módulo de estudo (isola a Trilha de progresso) |
| POST   | /api/users/me/accept-terms              | Sim  | Registra o aceite dos Termos de Uso (versão vigente) |
| GET    | /api/sections                           | Não  | Catálogo de seções (com `available` = há conteúdo?) |
| GET    | /api/dashboard/me                       | Sim  | Resumo do dashboard (inclui `sectionId` da seção atual) |

#### Planos e billing

| Método | Rota                                    | Auth | Descrição                        |
|--------|-----------------------------------------|------|----------------------------------|
| GET    | /api/plans                              | Não  | Listar planos                    |
| POST   | /api/billing/checkout                   | Sim  | Iniciar checkout                 |
| GET    | /api/billing/subscription               | Sim  | Status da assinatura             |
| DELETE | /api/billing/subscription/{id}          | Sim  | Cancelar assinatura              |
| POST   | /api/billing/webhook                    | Não  | Webhook do gateway de pagamento  |
| POST   | /api/billing/google/verify              | Sim  | Conferir compra do Google Play (app) e liberar o Premium — ver docs/GOOGLE_PLAY_BILLING.md |
| POST   | /api/billing/webhook/google             | Não  | Notificações do Google Play (Pub/Sub, `?token=`) |

#### Simulados

| Método | Rota                                    | Auth | Descrição                        |
|--------|-----------------------------------------|------|----------------------------------|
| GET    | /api/exams                              | Sim  | Listar simulados                 |
| POST   | /api/exams/{examId}/attempts            | Sim  | Iniciar tentativa (`{ adReward: true }` = Free começa grátis via anúncio Premiado do app) |
| GET    | /api/attempts/{attemptId}/questions/{n} | Sim  | Buscar questão da tentativa      |
| POST   | /api/attempts/{attemptId}/answers       | Sim  | Enviar resposta (escolha única `selectedOptionId` ou múltipla `selectedOptionIds`) |
| GET    | /api/attempts/{attemptId}/answers       | Sim  | Listar respostas (retomada)      |
| POST   | /api/attempts/{attemptId}/resume        | Sim  | (Re)abrir tentativa — tempo restante autoritativo do servidor (à prova de F5) |
| POST   | /api/attempts/{attemptId}/pause         | Sim  | Pausar simulado (servidor congela o timer) |
| POST   | /api/attempts/{attemptId}/finish        | Sim  | Finalizar simulado               |
| GET    | /api/attempts                           | Sim  | Listar tentativas do usuário     |
| POST   | /api/attempts/{attemptId}/unlock-score  | Sim  | Free libera a nota completa da tentativa após o anúncio Premiado (app) |
| GET    | /api/ads/config                         | Não  | Liga-desliga/frequência dos anúncios (web e app) + IDs dos blocos do AdMob (`app.units`) — editável em Admin → Anúncios |
| POST   | /api/ads/reward/trilha                  | Sim  | Free ganha moedas do intersticial premiado da Trilha (app, limite diário) |
| GET    | /api/ads/reward/hearts                  | Sim  | Vídeo de corações (app): liberado agora ou segundos até o próximo |
| POST   | /api/ads/reward/hearts                  | Sim  | Free ganha corações ao assistir o vídeo quando acabam (1º na hora; depois intervalo de `ads.reward.hearts_cooldown_minutes`, V87) |

#### Roleta de Questões

| Método | Rota                                    | Auth | Descrição                                      |
|--------|-----------------------------------------|------|------------------------------------------------|
| GET    | /api/roleta/trilhas                     | Sim  | Listar trilhas disponíveis por subject         |
| GET    | /api/roleta/trilhas/{trilhaId}/questions| Sim  | Buscar questões da trilha (sem gabarito)       |
| POST   | /api/roleta/sessions                    | Sim  | Iniciar ou retomar sessão de roleta            |
| GET    | /api/roleta/sessions/active             | Sim  | Buscar sessão ativa para uma trilha            |
| POST   | /api/roleta/sessions/{id}/answers       | Sim  | Validar resposta (retorna correto/errado + XP) |
| POST   | /api/roleta/sessions/{id}/finish        | Sim  | Finalizar sessão e creditar XP/moedas          |
| DELETE | /api/roleta/sessions/{id}               | Sim  | Abandonar sessão (crédito parcial)             |
| GET    | /api/roleta/config                      | Sim  | Configurações da roleta (filtros premium-only) |
| GET    | /api/roleta/hearts                      | Sim  | Estado dos corações (vidas) do usuário          |
| GET    | /api/roleta/stats                       | Sim  | Evolução de desempenho da roleta (acurácia/dia, por área, XP/moedas) |
| GET    | /api/roleta/powerups                    | Sim  | Inventário de power-ups do usuário |
| POST   | /api/roleta/powerups/grants/{id}/double | Sim  | Dobrar o power-up ganho (após assistir AD; Free) |
| POST   | /api/roleta/sessions/{id}/powerups/{code}/activate | Sim  | Ativar um power-up na questão atual |

> **Power-ups + Nível da Trilha (v0.90.0):** cada acerto na Trilha sobe dois contadores — o **Nível da Trilha global** (`user_progress.trilha_level`, p/ ranking futuro) e o **por trilha** (`user_trilha_levels`), curva `5 → +1/nível → teto 13`. Ao subir de nível **por trilha**, sorteia-se (ponderado por raridade) um **power-up** (`skip_question`, `reveal_answer`, `remove_wrong`, `extra_heart` [só Free]) para um **inventário acumulável** (`user_power_ups`), com **splash** e opção de **dobrar** (Free via AD simulado; Premium auto-dobra). Catálogo parametrizável em **`/admin/powerups`** (`/api/admin/powerups`, ADMIN). Migrations **V72** (`source_question_code`) e **V73** (níveis/power-ups).

> **Desbloqueio por trilha (XP):** as trilhas da Trilha (ex-roleta) são liberadas por **limiar de XP** — a trilha na posição *i* abre quando o XP total atinge `i × unlock_xp_per_trilha` (default 100). A **trilha de progresso do Início** (`GET /api/dashboard/me`) é **gerada dessas mesmas trilhas jogáveis** (PD-3.1): cada nó é uma trilha, com 3 subníveis (25 XP cada) entre os nós; o front renderiza os estados (concluído/atual/travado) e o "você está aqui" ao vivo pelo XP.

> **Isolamento por seção/módulo (v0.77.0):** as trilhas ficam **isoladas por seção de estudo** (`StudySection`: **Vestibular** [agrupa ENEM/FUVEST/UNICAMP/…], **Concurso**, **OAB**, **Residência**). `RoletaService.getTrilhas` **filtra** pela seção do usuário (não só prioriza) — cada módulo é uma jornada própria, começando no XP 0. A seção é a preferência guardada em `user_preferences.preferred_exam_type` e pode ser trocada por um **filtro "Módulo"** na Trilha de progresso do Início (combo `app-rf-combo`, `PUT /api/users/me/section`). Módulos **sem conteúdo** aparecem **bloqueados (🔒)** no filtro — `GET /api/sections` retorna `available` por seção. Sem preferência (ou "Todas"), mostra tudo.

#### Legal — Termos de Uso & Cookies (LGPD, v0.77.0)

- **Termos de Uso:** página pública `/termos` (rascunho revisável). O cadastro exige o aceite (checkbox obrigatório, `RegisterRequest.acceptedTerms`); usuários existentes e login Google veem um **modal bloqueante** ("Eu aceito / Não aceito") no app até aceitar. Aceite gravado em `users.terms_accepted_at`/`terms_version` (migration **V69**); versão vigente em `TermsPolicy.CURRENT_VERSION`; `POST /api/users/me/accept-terms`; `GET /api/users/me` expõe `termsAccepted`.
- **Consentimento de cookies:** banner na raiz do app (Aceitar/Rejeitar + link à Política), escolha persistida no navegador (`ConsentService`); `adsAllowed()` pronto para gatear anúncios/medição.

#### Roleta pública (guest — sem autenticação)

| Método | Rota                                    | Auth | Descrição                                      |
|--------|-----------------------------------------|------|------------------------------------------------|
| GET    | /api/public/roleta/questions?limit=10   | Não  | Lote de questões (só provas PUBLISHED, **sem gabarito**) para a amostra guest |
| POST   | /api/public/roleta/answer               | Não  | Valida uma resposta no servidor (stateless, sem XP/moedas/vidas) |

> Alimentam a **landing pública** (`/`) e a rota **`/roleta-demo`**: o visitante joga **10 questões** sem login (progresso persistido no navegador) e recebe o muro de cadastro. Rate-limited por IP; `/api/public/**` liberado no `SecurityConfig`.

#### Blog público (sem autenticação) + admin

| Método | Rota                                         | Auth  | Descrição |
|--------|----------------------------------------------|-------|-----------|
| GET    | /api/public/blog/posts?page=&size=&category=&q= | Não | Artigos publicados (mais recentes primeiro; `size` máx. 50; busca acento/caixa-insensível em título+resumo; sem `content`) |
| GET    | /api/public/blog/posts/{slug}                | Não   | Artigo completo (404 se rascunho, agendado no futuro ou inexistente) |
| GET    | /api/public/blog/posts/{slug}/related?limit=3 | Não  | Relacionados: mesma categoria primeiro, completando com os mais recentes |
| GET    | /api/public/blog/sitemap.xml                 | Não   | Sitemap do blog (`/blog` + artigos; `lastmod` = `updated_at`) — referenciado no `robots.txt` |
| GET/POST | /api/admin/blog/posts                      | ADMIN | Listar (todos os status) / criar artigo |
| GET/PUT/DELETE | /api/admin/blog/posts/{id}           | ADMIN | Detalhe / editar / excluir (a capa enviada sai do R2) |
| POST   | /api/admin/blog/posts/{id}/publish · /unpublish · /schedule | ADMIN | Publicar agora · voltar a rascunho · agendar (`{publishedAt}` no futuro) |
| POST   | /api/admin/blog/cover                        | ADMIN | Capa (multipart `file`, JPEG/PNG/WebP por magic bytes, máx. 5 MB) → R2 `blog/<uuid>.<ext>` |

> **Blog (v1.22.0):** tabela `blog_posts` (migration **V89**, sem seed — os artigos são escritos pelo admin em **Conteúdo → Blog**). Categorias fixas (`dicas`, `enem`, `vestibulares`, `concursos`, `novidades`, `plataforma` — "Usando a Sapiamente") espelhadas em `BlogCategory` (Java) e `BLOG_CATEGORIES` (TS). Status `DRAFT | PUBLISHED | SCHEDULED`; visível ao público = PUBLISHED/SCHEDULED com `published_at <= agora` (PUBLISHED com data futura vira SCHEDULED). Conteúdo em **Markdown** renderizado no front por `modules/blog/blog-markdown.ts` (escapa todo o texto do autor — HTML cru não é interpretado; links só http(s)/mailto/relativos; fórmulas `|math|…|/math|` → `\( \)` para o MathJax). O mesmo renderer alimenta a pré-visualização do editor no admin. `reading_minutes` é calculado no save (≈200 palavras/min) se não informado.
>
> **Blocos visuais do Markdown do blog:** tabelas GFM (`| a | b |` + `|---|---|`), caixas de destaque (citação iniciada por `[!DICA]`, `[!ATENCAO]`, `[!INFO]` ou `[!RESUMO]`), cartões de datas (bloco ` ```datas ` com `RÓTULO | data | descrição` por linha) e gráfico de barras (bloco ` ```barras ` com `titulo:`/`fonte:` e `rótulo | valor 0–100`). Listas numeradas viram passos.
>
> **Artigos versionados:** `docs/blog/posts/*.md` (front matter + Markdown; capas em `frontend/src/assets/blog/`). Publicar: botão **Importar .md** no editor do admin, ou `BLOG_ADMIN_EMAIL=… BLOG_ADMIN_PASSWORD=… node scripts/blog/importar-posts.mjs [--api URL] [--only slug] [--dry-run]` (cria ou atualiza por slug).
>
> **Nova matéria a partir de uma notícia:** a skill do Claude Code `blog-materia` (`.claude/skills/blog-materia/`) verifica os fatos em fontes oficiais, reescreve no padrão do blog (resumo, seções numeradas, cartões de datas, tabelas, caixas de destaque, chamada da Sapiamente e rodapé de verificação), gera a capa (`gerar-capa.mjs`) e salva o `.md` em `docs/blog/posts/` pronto para o **Importar .md**.

#### Gamificação & Economia

| Método | Rota                                    | Auth | Descrição                                      |
|--------|-----------------------------------------|------|------------------------------------------------|
| GET    | /api/coin-packages                      | Sim  | Pacotes de moedas da Loja                       |
| POST   | /api/billing/coins/checkout             | Sim  | Comprar pacote de moedas (local credita na hora)|

> Iniciar simulado (`POST /api/exams/{examId}/attempts`) debita moedas do plano Free (custo configurável; **402** sem saldo) e é grátis para Premium. `GET /api/exams` retorna `coinCost` por item.

> **Conquistas automáticas:** o `AchievementEngine` desbloqueia medalhas por evento (finalizar simulado, finalizar/abandonar roleta e a cada resposta na roleta), creditando o XP da medalha de forma idempotente. As respostas de finalização/submit retornam `unlockedAchievements`, e o frontend exibe uma **celebração animada** (carrossel quando há várias). No Perfil, as medalhas têm painel de hover (como desbloquear / quando foi conquistada) e entram em "Conquistas recentes".
>
> **Medalhas animadas (Lottie):** cada conquista tem animação própria em `frontend/src/assets/lottie/medals/<code>.json`, exibida pelo `<app-medal-icon>` (fallback: o emoji de `achievements.icon` para conquistas sem animação). As animações são geradas por código — edite `scripts/lottie/medals.mjs` e rode `node scripts/lottie/medals.mjs` (com `--mobile=<pasta mobile>` grava também no app Flutter); `node scripts/lottie/preview.mjs` gera uma folha de contato para revisar o desenho.

#### Desafios (3 dinâmicas + ranking dedicado)

| Método | Rota                                    | Auth | Descrição                                      |
|--------|-----------------------------------------|------|------------------------------------------------|
| GET    | /api/challenges                         | Sim  | Metas ativas do aluno (do admin) + progresso do ciclo (motor de progresso) |
| GET    | /api/ranking/{board}                    | Sim  | Placar de um board (`DAILY_CHALLENGE`/`SURVIVAL`/`MARATHON`) — top + sua posição |
| GET    | /api/daily-challenge                    | Sim  | **Dinâmica 1** — bloco fixo do dia (status + questões ou resultado). `?deferStart=true` só consulta (`AVAILABLE`, sem relógio) |
| POST   | /api/daily-challenge/start              | Sim  | "Jogar": inicia o relógio do desafio do dia e devolve as questões |
| POST   | /api/daily-challenge/submit             | Sim  | Envia as respostas do dia (pontuação 0–50; velocidade = desempate) |
| POST   | /api/survival/start                     | Sim  | **Dinâmica 3** — inicia/retoma a rodada de Morte Súbita |
| POST   | /api/survival/answer                    | Sim  | Responde (acerto avança; erro = morte súbita + ranking) |
| POST   | /api/marathon/start                     | Sim  | **Dinâmica 2** — inicia/retoma a sessão de Maratona |
| POST   | /api/marathon/answer                    | Sim  | Responde (acerto pontua base×combo, cumulativo; erro zera o combo) |
| POST   | /api/marathon/end                       | Sim  | Encerra a sessão (resumo + posição no ranking) |
| GET    | /api/public/players/{userId}            | Não  | Cartão do jogador (nome, rankings, conquistas) — hover no placar |
| GET    | /api/public/avatars/{userId}            | Não  | Foto do jogador (bytes) para o placar          |

> **Fundação de ranking** (`modules/ranking`): genérica por **board + ciclo** (DAILY/WEEKLY/MONTHLY, chave por ISO week), com modos **MAX** (recorde — Desafio Diário/Morte Súbita) e **ADD** (cumulativo — Maratona). A tela **Desafios** (`/desafios`) traz os 3 cards jogáveis + o placar embutido (troféu ouro/prata/bronze no pódio, foto do usuário e cartão no hover), acessível **sem participar**.

#### Ligas semanais (divisões com salas de ~30)

| Método | Rota            | Auth | Descrição                                      |
|--------|-----------------|------|------------------------------------------------|
| GET    | /api/league/me  | Sim  | Minha liga na semana: divisão + placar da **minha sala** (zonas de promoção/rebaixamento) + banner do último fechamento |

> **Ligas (estilo Duolingo):** 6 divisões (`LeagueTier` Bronze→Diamante). Todo XP creditado (`XpService.credit`) alimenta o board semanal `LEAGUE_XP` e, no 1º XP da semana, aloca o usuário numa **sala (coorte) de ~30** (`league_placements`) do seu tier — empacotamento na ordem de chegada, tamanho em `gamification.league.cohort_size`. O placar e a promoção/rebaixamento acontecem **dentro da sala** (não no tier inteiro), preservando a disputa mesmo com a base crescendo. Na virada da semana (segunda 00:05 BR, `LeagueResetJob`, idempotente) os primeiros `promote_count` sobem e os últimos `relegate_count` descem **por sala** (guarda anti-sobreposição em salas pequenas). Divisão persistente em `league_memberships`. Migrations **V68**; parâmetros editáveis no admin (`app_settings`). Surface no front: pílula **"Liga"** dentro do card Ranking em `/desafios`.

> **Metas do aluno** (motor de progresso): as metas configuradas no admin (`/api/admin/challenges`, tabela `challenges`) agora valem para o aluno. O `ChallengeProgressService` avança o progresso por **evento** (responder questão na roleta/simulado, finalizar simulado, sequência de acertos, ofensiva diária), rastreado por **ciclo** em `user_challenges` (reset *lazy* pela chave de período). Ao bater a meta, credita XP/moedas **uma única vez** (idempotente por `completed_at`). A tela `/desafios` mostra as metas ativas com barra de progresso; o CRUD admin fica em **Negócio → Desafios**.

#### Revisar meus erros (repetição espaçada — Leitner)

| Método | Rota                                    | Auth | Descrição                                      |
|--------|-----------------------------------------|------|------------------------------------------------|
| GET    | /api/review/summary                     | Sim  | Contagem da fila de revisão (vencidas + total) |
| GET    | /api/review/next?limit=20               | Sim  | Próximas questões vencidas para revisar (sem gabarito) |
| POST   | /api/review/{questionId}/answer         | Sim  | Responde a questão da revisão (retorna gabarito + comentário e atualiza a caixa de Leitner) |

> Toda questão que o aluno **erra em qualquer fonte** (simulado, trilha, Desafio Diário, Morte Súbita, Maratona) entra numa fila de **repetição espaçada** (algoritmo de Leitner, caixas 1–5): acertar na revisão sobe de caixa (espaça o retorno) e errar volta à caixa 1; ao dominar, a questão sai da fila. Modelo em `question_reviews` (uma linha por usuário+questão, migration **V67**); a rota do aluno é **`/revisar`**, com atalho no Início.

#### Ícones (coleção) · Datas de prova · Notificações no navegador (v1.33.0)

| Método | Rota                                    | Auth | Descrição |
|--------|-----------------------------------------|------|-----------|
| GET    | /api/users/me/avatars                   | Sim  | Coleção de ícones: 4 iniciais + os ganhos no prêmio diário (bloqueados com "como ganhar") |
| POST   | /api/users/me/avatar (`templateId`)     | Sim  | Aplica ícone da coleção como foto — 403 se bloqueado |
| GET    | /api/exam-events                        | Sim  | Provas futuras, dias restantes, escolhidas e o que o popup mostra hoje (`popup`) |
| PUT    | /api/exam-events/mine                   | Sim  | Define as provas que o aluno vai prestar |
| POST   | /api/exam-events/popup/dismiss          | Sim  | Fechou o popup (estado por usuário: 1x/dia; "Agora não" adia 7 dias) |
| GET    | /api/push/public-key                    | Sim  | Chave pública VAPID (`enabled:false` sem chave) |
| POST/DELETE | /api/push/subscriptions            | Sim  | Assinar/cancelar Web Push do navegador |
| *      | /api/admin/exam-events                  | ADMIN | CRUD das datas de prova |
| POST   | /api/admin/tri/recalculate-difficulty   | ADMIN | Reclassifica a dificuldade pela TRI (terços por área) |

> **Prêmio diário:** seg/ter/sáb moedas · **qua ícone novo** (sazonal na época: Verão, Carnaval, Páscoa, Junina, Primavera, Halloween, ENEM, Natal) · **qui power-up** · sex coração (Free) · dom simulado grátis. **Lembretes push** (fuso BR): Desafio do Dia 12h, "Já estudou hoje?" 19h, corações recarregados (Free) e **prova chegando** 9h (30/15/7/3/1/0 dias). Sem `VAPID_*` o envio é no-op. Endpoints só do perfil `dev`: `/api/dev/rewards/*?date=`, `/api/push/dev/*`, `/api/exam-events/dev/remind`.

#### Admin — Economia & Configurações (somente ADMIN)

| Método | Rota                                    | Descrição                                       |
|--------|-----------------------------------------|-------------------------------------------------|
| GET    | /api/admin/settings                     | Listar parâmetros (`app_settings`)              |
| PUT    | /api/admin/settings                     | Atualizar parâmetros (lote)                     |
| GET    | /api/admin/plans                        | Listar planos (todos)                           |
| PATCH  | /api/admin/plans/{id}                   | Atualizar plano (nome/preço/ativo)              |
| GET    | /api/admin/coin-packages                | Listar pacotes de moedas (todos)                |
| PATCH  | /api/admin/coin-packages/{id}           | Atualizar pacote (preço/moedas/bônus/ativo)     |
| POST   | /api/admin/users/grant                  | Conceder moedas (delta) e/ou vidas (absoluto)   |

> As imagens das questões são servidas diretamente pela CDN pública do Cloudflare R2 (`${R2_PUBLIC_BASE_URL}/questions/CODIGO.jpg`) — não há endpoint de proxy no backend.

### Swagger / OpenAPI

```
http://localhost:8080/swagger-ui.html
http://localhost:8080/v3/api-docs
```

### Criar usuário de teste

Registre diretamente em `http://localhost:4200/auth/register`.

> **Importante:** o login exige confirmação de e-mail. Após o cadastro, copie o link de confirmação que aparece no console do backend (linha `event=email_mock type=email_confirmation confirm_link=...`) e acesse no navegador. Isso confirma o e-mail e entra automaticamente no sistema.

Ou via script SQL (usuário já com e-mail verificado):

```bash
psql -U postgres -d answer_db -f db/INSERT_USUARIO_TESTE.sql
```

Credenciais: `admin@teste.com` / `Admin@123`

---

## Frontend (Angular 17)

### Configurar Google Client ID

Em `frontend/src/environments/environment.ts`, substitua o placeholder:

```typescript
export const environment = {
  production: false,
  apiUrl: 'http://localhost:8080/api',
  googleClientId: 'SEU_CLIENT_ID.apps.googleusercontent.com',
};
```

### Instalar dependências (primeira vez)

```bash
cd frontend
npm install
```

### Rodar em modo dev

```bash
cd frontend
npx ng serve
```

Sobe em **http://localhost:4200**

### Rotas disponíveis

| Rota                          | Auth | Descrição                                   |
|-------------------------------|------|---------------------------------------------|
| /                             | Não  | Landing pública (header do sistema, minijogo de 3 questões só no navegador, mapa da trilha, Fale Conosco); logado → Início |
| /roleta-demo                  | Não  | Roleta guest — 10 questões sem login, depois muro de cadastro |
| /fale-conosco                 | Não  | Fale Conosco (público)                      |
| /blog                         | Não  | Blog (listagem; `?categoria=&q=&page=`). Logado abre dentro do layout (topbar) |
| /blog/:slug                   | Não  | Artigo do blog (SEO/OG/JSON-LD `BlogPosting` do próprio post) |
| /auth/login                   | Não  | Login (e-mail/senha ou Google)              |
| /auth/register                | Não  | Cadastro (e-mail/senha ou Google)           |
| /auth/forgot-password         | Não  | Solicitar recuperação de senha              |
| /auth/reset-password          | Não  | Redefinir senha via token                   |
| /auth/confirm-email           | Não  | Confirmar e-mail → auto-login no dashboard  |
| /auth/confirm-email-change    | Não  | Confirmar alteração de e-mail               |
| /dashboard                    | Sim  | Dashboard principal                         |
| /simulados                    | Sim  | Listagem de simulados                       |
| /simulados/revisao/:id        | Sim  | Revisão de simulado finalizado              |
| /roleta                       | Sim  | Roleta de Questões                          |
| /planos                       | Sim  | Tela de planos e upgrade                    |
| /perfil                       | Sim  | Perfil do usuário                           |
| /desafios                     | Sim  | Desafios (3 dinâmicas + ranking embutido)   |
| /ranking                      | Sim  | Ranking dedicado (Desafio Diário/Morte Súbita/Maratona) |
| /admin                        | ADMIN| Área do administrador (painel de gestão)    |

---

## Área do Administrador (`/admin`)

Painel de gestão com shell próprio, separado do app do aluno. **Visual "Direção 1b" (v1.18.0):** navegação no topo (pílulas de grupo Geral · Conteúdo · Negócio · Inteligência · Sistema + sub-abas), tema **escuro (padrão) / claro** alternado no header e salvo em `localStorage` (`sapiamente-admin-theme`), tokens escopados em `.adm-root` (`styles/_admin-theme.scss`), fontes Lexend/JetBrains Mono/Material Symbols carregadas só no admin. Nova página **Saúde do sistema** (`/admin/sistema`) com os blocos técnicos (endpoints, status HTTP, pool HikariCP, JVM, logs) que antes ficavam na Visão geral — mesma fonte (`GET /api/admin/dashboard`). Inserir provas virou um *stepper* de 4 etapas; Questões reportadas, um mestre-detalhe. **Acesso restrito à role `ADMIN`**: o `adminGuard` exige a role, que viaja na claim `roles` do JWT (sobrevive a refresh). Usuários sem ADMIN são redirecionados ao `/dashboard`.

Páginas: **Visão geral** (observabilidade — KPIs, gráficos e logs ao vivo, hoje mockados até o Grafana), **Inserir provas** (upload PDF/JSON + imagens com parsing e preview), **Questões reportadas** (moderação), **Planos & preços** (preços editáveis + pacotes de moedas), **Usuários** (filtros + alteração manual de plano com auditoria), **Cupons** e **Configurações** (economia, feature flags, broadcast).

**Inteligência (v1.26.0)** — análises para decisão, só com dados que o sistema já guarda (contas ADMIN ficam de fora). Cada página abre com uma **Leitura guiada** (achados já escritos em frases):

| Método | Rota | Descrição |
|--------|------|-----------|
| GET | /api/admin/insights/difficulties?days=&source=ALL\|SIMULADO\|TRILHA&examType=&minAnswers= | **Onde os alunos erram** (`/admin/dificuldades`): acerto por disciplina (fácil/média/difícil, tempo certo×errado, "chute rápido" = erro < 20 s no simulado), questões que mais derrubam com a **alternativa errada que mais engana** (distribuição por alternativa + atalho para a revisão da prova), contagem de "pegadinhas" (errada mais marcada que a certa) e **dificuldade cadastrada desalinhada** |
| GET | /api/admin/insights/conversion?days= | **Conversão Premium** (`/admin/conversao`): alunos cadastrados no período → jornada (e-mail, onboarding, 1ª questão, 3+ dias, simulado, limite do Free, pagou), quem paga × quem não paga (1ª semana), limites do Free (nota bloqueada, simulado com moedas, sem corações, vídeo premiado) com a conversão de cada grupo, conversão por origem/plataforma/foco e os **Free mais ativos** (30 dias). Cortesia do admin não conta como conversão |

SQL nativo somente leitura em `InsightsQueries` (respostas de `attempt_answers` + `roleta_session_answers`); a lógica (rankings, funil, achados) fica em `AdminInsightsService`, testada sem banco.

**Medição de navegação (Camada 2, v1.27.0)** — eventos de uso gravados em `analytics_events` (migration **V90**), só de quem **aceitou os cookies de medição** no banner (`ConsentService.measurementAllowed()`):

| Método | Rota | Auth | Descrição |
|--------|------|------|-----------|
| POST | /api/events | Não (token opcional) | Lote de até 50 eventos `{anonymousId, sessionId, events[{name, path, props, at}]}`. Catálogo **fechado** em `AnalyticsEventCatalog` (`page_view`, `plans_viewed{from}`, `paywall_shown{reason}`, `checkout_started{kind,plan,pack,coupon}`, `checkout_returned{kind,status}`, `simulado_exit{reason,answered,total,question}`, `app_open`); propriedades fora do catálogo ou com texto livre são descartadas; o usuário vem do token, nunca do corpo; telas `/admin` não entram. Rate limit 30/min |

O site envia pelo `AnalyticsService` (Angular): `page_view` a cada navegação, `?from=` em todos os CTAs de upgrade, paywalls (nota bloqueada, sem moedas, sem corações, trilha Premium), ida/volta do pagamento e saídas do simulado; lote a cada 15 s ou ao sair da página (`fetch keepalive`). O id anônimo do navegador (`localStorage`) liga as visitas antes e depois do cadastro e é apagado se o aluno rejeitar a medição. No admin, **Conversão Premium** ganhou o funil "viu um limite → abriu os planos → foi ao pagamento → assinou", a origem das visitas aos planos e o efeito de cada paywall; **Onde os alunos erram** ganhou "Saídas do simulado". **Retenção:** `AnalyticsRetentionJob` (diário, 4h30 BR) apaga eventos mais velhos que `analytics.retention_days` (padrão 365, mínimo 30, editável em Configurações); excluir a conta apaga os eventos dela (`ON DELETE CASCADE`). **App (a partir da 1.0.11):** pede a medição num aviso na tela inicial (e Perfil → Configurações → Privacidade), envia `app_open`, abas/telas com os mesmos caminhos do site, limites do Free e saídas do simulado, marcados como plataforma `APP`.

**País de acesso e linha do tempo do usuário (v1.38.0)** — cada evento de uso grava o país (ISO alpha-2, do cabeçalho `CF-IPCountry` da Cloudflare; só o país, nunca o IP) em `analytics_events.country` (migration **V102**). Os logs do backend enviados ao Loki terminam em `| user=<e-mail> country=<país>` (`RequestLogContextFilter`, via MDC). No Grafana, o painel **"Sapiamente — Linha do tempo do usuário"** (`observability/grafana/dashboards/user-timeline.json`) mostra, pelo e-mail, o que a pessoa fez, quando e de onde (retenção do Loki: 7 dias). Detalhes em `docs/OBSERVABILIDADE.md` §9.

As páginas de Usuários/Planos/Cupons/Config ainda usam o `AdminDataService` mock (signals). **Provas já está ligada ao backend real:**

| Método | Rota | Descrição |
|--------|------|-----------|
| POST   | /api/admin/provas | Upload multipart (JSON `{exam, questions}` ou PDF) + imagens + **gabarito PDF** opcional + `jobId` → cria a prova em DRAFT |
| POST   | /api/admin/provas/{provaId}/images | Enviar imagens avulsas (R2) + `jobId` opcional |
| GET    | /api/admin/provas/progress/{jobId} | Progresso REAL da importação em andamento (`{phase, current, total, done}`) |
| GET    | /api/admin/provas?status= | Lista uploads (mais recentes primeiro) |
| PATCH  | /api/admin/provas/{provaId}/status | Publicar / rascunho / agendar (DRAFT \| PUBLISHED \| SCHEDULED) |
| GET    | /api/admin/provas/{provaId} | Detalhe para revisão (questões **com gabarito**) |
| PUT    | /api/admin/provas/{provaId} | Editar metadados da prova (nome, banca, ano, dia, duração, tags) |
| DELETE | /api/admin/provas/{provaId} | Excluir prova inteira (questões, alternativas e uploads) |
| POST   | /api/admin/provas/{provaId}/questions | Adicionar questão em branco (5 alternativas A–E) |
| PUT    | /api/admin/provas/{provaId}/questions/{questionId} | Editar questão (enunciado, dificuldade, disciplina, tipo, alternativas) |
| DELETE | /api/admin/provas/{provaId}/questions/{questionId} | Remover questão |

O upload de JSON transforma `{exam, questions}` em `exams + exam_tags + questions + question_tags + answers` (status DRAFT, invisível ao aluno até publicar). O **PDF é extraído automaticamente** (LeitorPdf, ver abaixo) — texto por colunas, imagens e cruzamento com o gabarito — nascendo também em DRAFT. Imagens são referenciadas no enunciado via `|img|CODE.jpg|/img|` e armazenadas no **Cloudflare R2**. A tela `/admin/provas/:provaId/revisar` permite revisar/editar antes de publicar: editar metadados, adicionar/remover questões e alternativas, alternar **escolha única/múltipla**, pré-visualizar a questão como o aluno vê (modal) e excluir a prova.

**Barra de progresso REAL:** a tela Inserir provas gera um `jobId` por envio, faz polling de `GET /api/admin/provas/progress/{jobId}` e mostra a fase real do processamento — *"Enviando arquivo… X%"* (bytes de rede) → *"Processando questões 45/90"* → *"Gravando imagens 3/12"*. O andamento é publicado em memória pelo `ImportProgressRegistry` a cada questão persistida e cada imagem gravada no R2.

**Loaders com identidade visual:** enquanto algo carrega, as **telas do aluno** exibem o mascote (sapo) "dançando" (`app-mascot-loader`) e as **telas admin** um círculo girando com "Aguarde" (`app-admin-spinner`) — ambos em `frontend/src/app/shared/components`.

**Múltipla escolha (`questionType`):** questões podem ser `single` (escolha única) ou `multiple` (várias corretas). No simulado, a correção exige marcar **exatamente** o conjunto de corretas; a resposta guarda o conjunto em `attempt_answers.selected_option_ids`. A **Roleta não serve questões múltiplas** (é seleção única) — disciplina só com múltipla não aparece como trilha.

> Provas criadas via upload nascem **DRAFT** e só aparecem nos simulados do aluno após publicar — a listagem `GET /api/exams` filtra por `status = PUBLISHED`.

### Importação de PDF + gabarito (LeitorPdf — v0.30.0)

O upload de **PDF** deixou de ser só `REVIEW_REQUIRED`: o `PdfExamExtractor` (Apache PDFBox) extrai o conteúdo mecanicamente e cria a prova em **DRAFT** para revisão. Recursos:

- **Leitura por colunas** (ENEM é diagramado em 2 colunas) — evita que enunciados e alternativas se misturem.
- **Segmentação robusta:** detecta "QUESTÃO N" + alternativas A–E (ancorada no **último** conjunto completo, para um enunciado que começa com "A" não virar alternativa) e remove marca d'água/rodapé do caderno (`ENEM2025…`, área em caixa alta, cor, nº de página, bullets).
- **Extração de imagens** embutidas (dedup por hash) → R2.
- **Cruzamento com o gabarito** (2º arquivo PDF opcional, `GabaritoPdfParser`): casa `número → letra` e marca a alternativa correta, tratando **anuladas** e, no Dia 1, as colunas **inglês/espanhol** separadamente.
- **Metadados automáticos:** área/disciplina por faixa de numeração (Linguagens 1–45 / Humanas 46–90 / Natureza 91–135 / Matemática 136–180), origem (`ENEM {ano}`) e **marcação de língua** (inglês/espanhol) com `hasLanguageSelection` ligado quando há questões repetidas. **A seleção de língua é auto-ligada em qualquer import** (JSON ou PDF) quando a prova traz questões de inglês **e** espanhol (`QuestionLanguageUtil`).
- **Código de questão único** por importação (namespaced pelo `exam_code`) — reimportar não colide.
- Card **"Dados da prova"** pré-preenchido no upload (nome/banca/ano/dia inferidos do nome do arquivo; **duração** e **disciplina** em combo box) e aplicado à prova ao enviar.

Limites (rascunho para revisão): fórmulas e conteúdo em imagem não viram texto; fragmentos raros de rodapé podem sobrar. Tudo é sinalizado nos avisos do upload e ajustado na revisão. Validado em provas/gabaritos reais do ENEM 2023–2025 (Dia 1 e Dia 2).

### Suporte da Roleta (admin — v0.29.0)

Página **Conteúdo → Roleta**: cria/mantém **roletas curadas** (nova tabela `roleta_trilhas`, migration V48) que **coexistem** com as trilhas por disciplina. Cada roleta define nome/emoji/área, gate **FREE|PREMIUM** e seleção das questões **por tags** ou **por questões específicas** (picker de busca). As **trilhas por disciplina** (virtuais) também aparecem na lista e podem ser customizadas (nome/emoji/descrição/plano) via **override** (tabela `roleta_subject_overrides`, migration V51) — editadas em um **modal**. Aba **Métricas** mostra jogadas por roleta (tabela + gráfico).

| Método | Rota | Descrição |
|--------|------|-----------|
| GET    | /api/admin/roleta/trilhas | Lista roletas curadas + trilhas por disciplina |
| POST   | /api/admin/roleta/trilhas | Cria roleta curada (TAGS ou QUESTIONS) |
| PUT    | /api/admin/roleta/trilhas/{id} | Edita roleta curada |
| DELETE | /api/admin/roleta/trilhas/{id} | Remove roleta curada |
| PUT    | /api/admin/roleta/subjects | Customiza uma trilha por disciplina (nome/emoji/descrição/plano) |
| DELETE | /api/admin/roleta/subjects?subject= | Restaura a trilha por disciplina ao padrão |
| GET    | /api/admin/roleta/questions/search | Picker de questões (escolha única) |
| GET    | /api/admin/roleta/metrics | Jogadas por roleta (agregado) |

### Suporte aos Desafios (admin — v0.29.0)

Página **Negócio → Desafios**: scaffold de CRUD de metas/challenges (migration V49 `challenges`). O motor de progresso do aluno é fase futura.

| Método | Rota | Descrição |
|--------|------|-----------|
| GET    | /api/admin/challenges?active= | Lista desafios |
| POST   | /api/admin/challenges | Cria desafio (escopo DAILY/WEEKLY, meta, recompensa) |
| PUT    | /api/admin/challenges/{id} | Edita desafio |
| DELETE | /api/admin/challenges/{id} | Remove desafio |
| PATCH  | /api/admin/challenges/{id}/active | Ativa/desativa |

### Metadados internos de questão (admin — v0.29.0)

Na revisão da prova (`/admin/provas/:id/revisar`), cada questão ganhou uma seção **Metadados internos** (só admin, nunca exibida ao aluno): **origem/fonte** (derivada, read-only), **tags** editáveis, **observação interna** e **pares chave-valor** (coluna `questions.internal_note` + tabela `question_metadata`, migration V50).

Para conceder ADMIN a um usuário, use a migration de exemplo `V25__grant_admin_to_owner.sql` ou um `INSERT` em `user_roles`. As roles entram no JWT no momento do login — após receber a role, faça logout/login.

---

## Arquitetura resumida

```
backend/
├── config/           ← SecurityConfig, OpenApiConfig, GoogleJwtConfig, RoletaConfig
├── shared/
│   ├── email/        ← EmailProvider (interface) + MockEmailProvider
│   ├── entity/       ← User, Role, UserProgress, Achievement,
│   │                    TrailNode, UserAchievement, UserTrailProgress
│   ├── payment/      ← PaymentProvider (interface) + MockPaymentProvider
│   ├── plan/         ← PlanFeatureService
│   ├── repository/   ← UserRepository, RoleRepository, AchievementRepository,
│   │                    TrailNodeRepository, UserTrailProgressRepository, etc.
│   ├── security/     ← JWT, JwtAuthenticationFilter, UserDetailsServiceImpl
│   └── service/      ← XpService (crédito de XP, streak)
└── modules/
    ├── auth/         ← AuthService, GoogleAuthService, token stores
    ├── dashboard/    ← GET /dashboard/me (streak, XP, conquistas, trilha reais)
    ├── exams/        ← ExamController, AttemptController, services, DTOs
    ├── storage/      ← R2StorageService (upload de imagens para Cloudflare R2)
    ├── profile/      ← GET/PATCH /users/me, alteração de e-mail e senha
    ├── roleta/       ← RoletaController, RoletaService, entidades, repositórios, DTOs
    ├── ranking/      ← fundação de ranking (board+ciclo, MAX/ADD) + placar público
    ├── dailychallenge/ ← Dinâmica 1: bloco fixo diário + ranking
    ├── survival/     ← Dinâmica 3: Morte Súbita (1 vida, ofensiva)
    ├── marathon/     ← Dinâmica 2: Maratona (pontos ilimitados + combos)
    ├── plans/        ← GET /plans
    └── billing/      ← Checkout, Subscription, Webhook

frontend/src/app/
├── core/
│   ├── guards/       ← auth.guard.ts
│   ├── interceptors/ ← jwt.interceptor.ts
│   ├── models/       ← auth.model, user.model, plan.model
│   └── services/     ← auth, user, plans, google-auth, image-url (resolve CDN R2)
├── layout/           ← main-layout, topbar (navegação + logout)
├── shared/
│   └── pipes/        ← format-text.pipe.ts (formata enunciados, renderiza imagens)
└── modules/
    ├── auth/         ← login, register, forgot-pw, reset-pw,
    │                    confirm-email, confirm-email-change
    ├── dashboard/    ← cards de progresso, trilha SVG, conquistas, streak (dados reais)
    ├── simulados/    ← listagem, execução (simulado-execucao) e revisão (simulado-revisao)
    ├── roleta/       ← Roleta de Questões (seleção de trilha, partida, resumo)
    ├── landing/      ← landing pública (rota /): minijogo, mapa da trilha e Fale Conosco no rodapé
    ├── experimente/  ← roleta guest (/roleta-demo) — 10 questões sem login
    ├── planos/       ← tela de planos com checkout
    ├── perfil/       ← perfil, XP bar, edição de nome, alteração de e-mail
    ├── desafios/     ← Desafios: 3 dinâmicas jogáveis (Desafio Diário, Morte
    │                    Súbita, Maratona) + ranking embutido com foto/hover
    ├── ranking/      ← ranking dedicado (usa o LeaderboardComponent)
    └── admin/        ← Área do administrador (dashboard, provas, usuários,
                         planos, cupons, config) — guard por role ADMIN
```

---

## Estado atual

| Camada         | Status                                                                                  |
|----------------|-----------------------------------------------------------------------------------------|
| Persistência   | PostgreSQL local (dev) / Neon (prod)                                                    |
| Migrations     | Flyway ativo — V1 a V69 aplicadas automaticamente ao subir                              |
| E-mail         | `MockEmailProvider` — loga links no console do backend                                  |
| Pagamento      | `MockPaymentProvider` — URLs mockadas, sem cobrança real                                |
| Autenticação   | JWT (access 1h + refresh) + Google OAuth · claim `roles` no token                       |
| Admin          | Painel `/admin` por role ADMIN · **Provas ligada ao backend** (upload/revisão); demais páginas mock |
| Segurança      | Headers: HSTS, CSP, COOP, Referrer-Policy · Rate limiting · Audit logs                  |
| Simulados      | Listagem, execução, pausa, retomada, revisão e resultado por matéria · filtro por `status=PUBLISHED` |
| Roleta         | Filtros de Prova e Dificuldade · ícones Lottie por matéria · dificuldade adaptativa · sessão retomável |
| Dashboard      | Streak, XP, nível, conquistas e trilha de progresso com dados reais                     |
| Imagens        | Armazenadas no Cloudflare R2 e servidas pela CDN pública (`${R2_PUBLIC_BASE_URL}/questions/CODIGO.jpg`) |
| Questões       | ENEM 2025 + FUVEST 2026 Fase 1 importadas via scripts de dados (re-seed FUVEST pendente) |

### E-mail em desenvolvimento

O `MockEmailProvider` loga todos os links no console do backend. Procure pelas linhas:

```
event=email_mock type=email_confirmation    confirm_link=http://localhost:4200/auth/confirm-email?token=...
event=email_mock type=password_reset        reset_link=http://localhost:4200/auth/reset-password?token=...
event=email_mock type=email_change_verification  confirm_link=http://localhost:4200/auth/confirm-email-change?token=...
```

Para ativar o envio real, preencha `BREVO_API_KEY` no `.env` (dev ou prod): o `BrevoEmailProvider` assume automaticamente o lugar do mock (mesmo padrão do Asaas). Sem a chave, segue o mock.

---

## Correções e melhorias recentes

### Roleta de Questões — filtros e ícones (`/roleta`)

**Contexto / problemas corrigidos**

Três bugs reportados na tela da Roleta:

1. **Filtro "Prova" não funcionava** — o `<select>` mudava, mas a grade de trilhas nunca filtrava. Causa: `trilhasVisiveis()` ignorava `provaFilter()` de propósito, porque o backend não informava a que prova cada trilha pertencia.
2. **Filtro "Dificuldade" não filtrava os cards** — servia apenas como "modo treino" (fixar o nível durante a partida); nunca filtrava as trilhas exibidas, pois o backend não enviava contagem de questões por dificuldade.
3. **Ícones das matérias** — só `📚→book.json` e `🌍→planet.json` tinham Lottie; todas as demais matérias caíam no emoji `📖` (livro estático).

**Backend**

- `TrilhaItem` (DTO) — novos campos: `List<String> examTypes`, `long easyCount`, `long mediumCount`, `long hardCount`.
- `QuestionRepository` — duas queries novas:
  - `findDistinctExamTypesBySubject(subject)` — famílias de prova (`exam_type`) das questões de uma disciplina, via join `Question↔Exam`. Alimenta o filtro "Prova".
  - `countDifficultiesBySubject(subject)` — contagem agrupada por dificuldade (`List<Object[]>` de `[difficulty, count]`). Alimenta o filtro "Dificuldade".
- `RoletaService.getTrilhas` — popula os novos campos por trilha. Helper `diffCounts(subject)` soma em `[easy, medium, hard]`; dificuldade nula/desconhecida cai em `MEDIUM` (mesmo default usado ao servir questões).

**Frontend**

- `roleta.model.ts` — `TrilhaItem` recebeu `examTypes: string[]`, `easyCount`, `mediumCount`, `hardCount`.
- `roleta.component.ts`:
  - `trilhasVisiveis()` agora filtra de verdade: **Prova** (a trilha tem questões da família selecionada) e **Dificuldade** (a trilha tem ≥ 1 questão daquele nível). O "modo treino" (nível fixo na partida) foi preservado — os dois comportamentos coexistem.
  - Substituído o mapa de ícone por-emoji por um resolver por palavra-chave acento-insensível (`trilhaAnim`): Matemática → `math.json`, Humanas/História/Geografia/Filosofia/Sociologia → `planet.json`, Natureza/Física/Química/Biologia → `atom.json`, Linguagens/Códigos/Português/Literatura/Redação/línguas → `book.json`, fallback animado `lightbulb.json` para qualquer matéria sem match. Humanas tem prioridade sobre Natureza (ambas contêm "ciências").
- `roleta.component.html` — estado vazio agora é genérico ("Nenhuma trilha corresponde a estes filtros / Tente outra prova ou nível de dificuldade"), pois o filtro de dificuldade também pode esvaziar a grade.

**Novos assets Lottie** (`frontend/src/assets/lottie/`)

| Arquivo | Descrição |
|---|---|
| `atom.json` | Núcleo + 3 órbitas + 2 elétrons girando (Ciências da Natureza) |
| `math.json` | Operadores ＋ − × ÷ pulsando (Matemática) |
| `lightbulb.json` | Lâmpada com brilho/raios pulsando (fallback genérico) |

**Notas de comportamento (fiel ao dado, não são bugs)**

- **Prova:** conteúdo atual é 100% ENEM → "Todas" e "ENEM" mostram as mesmas trilhas. O filtro vai estreitar automaticamente quando outras provas forem importadas (Fase 7).
- **Dificuldade:** o filtro reflete a dificuldade gravada nas questões. Se a importação marcou tudo como `MEDIUM`, "Fácil" e "Difícil" mostram estado vazio até existirem questões nesses níveis.

**Testes**

- Backend: `RoletaServiceTest` atualizado com stubs das novas queries e asserts dos novos campos (inclui caso de dificuldade nula → MEDIUM). 17/17 verdes.
- Frontend: factory `makeTrilha` do `dashboard.component.spec.ts` atualizada com os campos novos. Suíte completa 142/142 verde; `ng build` limpo.

**Arquivos tocados**

```
backend/src/main/java/com/platform/modules/roleta/dto/TrilhaItem.java
backend/src/main/java/com/platform/modules/roleta/RoletaService.java
backend/src/main/java/com/platform/modules/exams/repository/QuestionRepository.java
backend/src/test/java/com/platform/modules/roleta/RoletaServiceTest.java
frontend/src/app/modules/roleta/roleta.model.ts
frontend/src/app/modules/roleta/roleta.component.ts
frontend/src/app/modules/roleta/roleta.component.html
frontend/src/app/modules/dashboard/dashboard.component.spec.ts
frontend/src/assets/lottie/atom.json          (novo)
frontend/src/assets/lottie/math.json          (novo)
frontend/src/assets/lottie/lightbulb.json     (novo)
```

---

## Correção TRI (ENEM)

Correção por **Teoria de Resposta ao Item** (modelo 3PL como o ENEM, **D=1.0** — métrica dos `NU_PARAM`
publicados do INEP, validada contra a nota oficial): proficiência **θ por EAP** (40 pontos de quadratura,
priori N(0,1)) → **nota bruta = 100·θ + 500** (métrica interna, uma escala por área) → **equalização**
linear por área (`slope`/`intercept`) que leva à **escala oficial do INEP**. A nota depende do **padrão de
respostas** (coerência), não só do total de acertos. Doc completa: [`docs/CORRECAO_TRI.md`](docs/CORRECAO_TRI.md).

Funciona em **dois modos**, resolvidos item a item:

- **COM CSV (calibrado):** importa os parâmetros `a,b,c` dos **microdados do INEP**
  (`ITENS_PROVA_AAAA.csv`), casando `CO_ITEM` com o `question_code` da questão.
- **SEM CSV (Fase A):** quando não há calibração, provas **ENEM** recebem uma estimativa TRI com
  **parâmetros sintéticos por dificuldade** (`SyntheticTriParams`) — preserva a coerência, mas não é
  a nota oficial. A tela de resultado rotula a procedência por área: **calibrado (INEP)** /
  **estimativa (não calibrado)** / **misto**, e se a área foi **equalizada** (selo "escala INEP") ou
  ficou na métrica interna.

**Equalização (linking).** `100·θ + 500` sozinho é a métrica interna e não coincide com a escala do INEP.
Os coeficientes `slope`/`intercept` por prova×área são gerados **offline** (o backend nunca processa o
arquivo de microdados de ~2 GB) pelo script [`scripts/tri/gerar_equacao_enem.mjs`](scripts/tri/gerar_equacao_enem.mjs)
(lê `ITENS_PROVA` + `RESULTADOS`, estima θ e regride a nota oficial → CSV `area;slope;intercept;r;rmse;n`)
e importados na revisão da prova. Só áreas **100% calibradas** são equalizadas; MIXED/sintético ficam na
métrica interna, rotulados como estimativa.

Fluxo no admin:

- **JSON x TRI ENEM** (menu Conteúdo): sobe o(s) JSON(s) da prova (Dia 1/Dia 2) + o CSV do ano e
  preenche o campo `coItem` com o `CO_ITEM` (**preservando o `question_code` original**), casando
  **por área** (cada área é um `CO_PROVA` distinto no microdados) pelos **gabaritos** (com
  `TP_LINGUA`/idioma). Toggle **Juntar Dia 1+Dia 2** (Completo) ou **provas separadas** (com `examCode`
  distinto por dia); botão **Baixar JSON casado** para guardar o arquivo. Abre o resultado em
  **Inserir provas**.
- **Inserir provas** → card **Correção TRI** (sempre visível): importa o CSV **uma vez** e calibra as
  questões já no banco por `CO_ITEM` (deduplicando itens repetidos em vários cadernos). A constante **D
  fica travada em 1.0** (métrica dos microdados).
- **Revisar prova** → card **Equalização TRI**: importa o `eq_AAAA.csv` (gerado pelo script) por prova.
- **Import = substituir:** reenviar uma prova de mesmo `examCode` pede confirmação e **substitui** a
  anterior (nunca cria cópia com sufixo, que quebraria o casamento por `CO_ITEM`).

Passo a passo completo: [`docs/GUIA_IMPORTAR_PROVA_ENEM_CALIBRADA.md`](docs/GUIA_IMPORTAR_PROVA_ENEM_CALIBRADA.md).

| Método | Rota | Descrição |
|--------|------|-----------|
| POST   | /api/admin/tri/import     | Importa parâmetros dos microdados (CSV) — casa `CO_ITEM`↔`question_code` |
| POST   | /api/admin/tri/equating   | Importa coeficientes de equalização por área (CSV) — grava em `exam_area_equating` |
| GET    | /api/admin/tri/summary    | Resumo do acervo (calibrados / anulados / não-calibrados) |

> A nota TRI por área (θ, PSD, itens, procedência e flag `equalized`) volta em
> `FinishAttemptResponse.triResult` ao finalizar o simulado. Sem itens utilizáveis, cai no fallback da
> estimativa por dificuldade.

---

## Migrations (Flyway)

Apenas alterações de **estrutura** entram como migrations. Scripts de dados ficam em `backend/scripts/data/`.

| Versão | Arquivo                                       | Descrição                                                        |
|--------|-----------------------------------------------|------------------------------------------------------------------|
| V1–V12 | `SCRIPT_BD_TESTADO.sql` (consolidado)         | Schema base: users, exams, attempts, plans                       |
| V13    | `V13__populate_question_subjects.sql`         | Popula campo `subject` nas questões                              |
| V14    | `V14__create_roleta_sessions.sql`             | Tabelas `roleta_sessions` e `roleta_session_answers`             |
| V15    | `V15__add_login_bonus_date.sql`               | Campo `last_login_bonus_date` em `user_progress`                 |
| V16    | `V16__create_auth_tokens.sql`                 | Tabela `auth_tokens` (tokens de confirmação e reset)             |
| V17    | `V17__create_refresh_tokens.sql`              | Tabela `refresh_tokens` (rotação de refresh token)               |
| V18    | `V18__add_past_due_subscription_status.sql`   | Adiciona `PAST_DUE` ao status de assinatura                      |
| V19    | `V19__add_profile_preferences_avatar.sql`     | Tabelas `user_avatars` e `user_preferences`; `longest_streak`    |
| V20    | `V20__expand_trail_to_10_nodes.sql`           | Expande trilha de progresso para 10 nós                          |
| V21    | `V21__fix_enem_exam_type.sql`                 | Corrige `exam_type` do ENEM                                      |
| ~~V22~~| `V22__import_fuvest_2026_fase1.sql` *(perdida)*| Import de dados FUVEST aplicado no banco; arquivo nunca commitado e perdido. Tolerado por `ignore-migration-patterns: "*:missing"`. **Re-seed pendente.** |
| V23    | `V23__convert_user_status_to_varchar.sql`     | Converte `users.status` de enum para VARCHAR + CHECK            |
| V24    | `V24__convert_subscription_status_to_varchar.sql` | Converte status de assinatura para VARCHAR + CHECK         |
| V25    | `V25__grant_admin_to_owner.sql`               | Concede role ADMIN ao usuário dono (idempotente)               |
| V26    | `V26__create_prova_uploads_and_exam_status.sql` | Coluna `status` em `exams` (DRAFT/PUBLISHED/SCHEDULED) + tabela `prova_uploads` |
| V27    | `V27__add_duration_to_exams.sql`              | Coluna `duration` em `exams` (estava no ORM, faltava no banco)  |
| V28    | `V28__convert_question_enums_to_varchar.sql`  | Converte `questions.language`/`question_type` de enum para VARCHAR |
| V29    | `V29__create_app_settings.sql`                | Tabela `app_settings` (parâmetros editáveis em runtime) + seeds de gamificação/economia |
| V30    | `V30__create_coin_transactions_and_hearts.sql`| Ledger `coin_transactions` + coluna `user_progress.hearts_reset_at` |
| V31    | `V31__create_coin_packages.sql`               | Tabela `coin_packages` (+ seed dos pacotes da Loja)            |
| V32    | `V32__add_feature_coin_store_setting.sql`     | Seed `feature.coin_store_enabled` (liga/desliga a Loja)         |
| V33    | `V33__add_roleta_streak_counters.sql`         | `roleta_sessions.correct_streak` + `wrong_streak` (motor de conquistas) |
| V34    | `V34__add_attempt_timer_snapshot.sql`         | `exam_attempts.timer_updated_at` + `timer_running` (snapshot do timer, F5-safe) |
| V35    | `V35__add_hearts_purchase_settings.sql`       | Seeds de compra de corações com moedas (preços/quantidade)      |
| V36    | `V36__add_selected_option_ids_to_attempt_answers.sql` | Coluna `selected_option_ids` (múltipla escolha no simulado) |
| V37    | `V37__create_coupons.sql`                     | Tabela `coupons` (cupons de desconto geridos pelo admin)        |
| V38    | `V38__create_coupon_redemptions.sql`          | Ledger `coupon_redemptions` (1 resgate por cupom+usuário)       |
| V39    | `V39__create_question_assets.sql`             | Rastreio de imagens de questões no Cloudflare R2                |
| V40    | `V40__hearts_reset_interval_to_minutes.sql`   | Intervalo de recarga de corações migrado de horas → minutos     |
| V41    | `V41__create_question_reports.sql`            | Tabela `question_reports` (denúncias de questões pelos alunos)  |
| V42    | `V42__create_question_tri_params.sql`         | Parâmetros TRI (`a,b,c,D,status,área`) por questão (correção ENEM por TRI) |
| V43    | `V43__add_comment_to_answers.sql`             | Comentário por alternativa nas respostas                        |
| V44    | `V44__create_question_report_resolutions.sql` | Histórico de resolução das denúncias de questões               |
| V45    | `V45__add_language_selection_to_exams.sql`    | Seleção de língua estrangeira (ENEM/FUVEST)                     |
| V46    | `V46__create_contact_messages.sql`            | Tabela `contact_messages` (Fale Conosco)                        |
| V47    | `V47__add_onboarding_preferences.sql`         | Coleta de perfil + tutorial: `preferred_area`/`preferred_exam_type`/`onboarding_completed`/`roleta_tutorial_seen` |
| V48    | `V48__create_roleta_trilhas.sql`              | Roletas curadas pelo admin (`roleta_trilhas` + tags/questions)  |
| V49    | `V49__create_challenges.sql`                  | Tabela `challenges` (scaffold de desafios do admin)             |
| V50    | `V50__add_question_internal_metadata.sql`     | `questions.internal_note` + tabela `question_metadata`          |
| V51    | `V51__create_roleta_subject_overrides.sql`    | Override das trilhas por disciplina (nome/emoji/plano)          |
| V52    | `V52__create_exam_area_equating.sql`          | Coeficientes de equalização TRI (`slope`/`intercept`) por prova×área |
| V53    | `V53__add_position_to_questions.sql`          | `questions.position` (ordem da prova; corrige embaralhamento)   |
| V54    | `V54__add_roleta_unlock_xp_setting.sql`       | Setting `gamification.roleta.unlock_xp_per_trilha` (desbloqueio por XP) |
| V55    | `V55__add_rewards_calendar.sql`               | Calendário de recompensas + voucher de simulado (`user_progress` + settings) |
| V56    | `V56__create_ranking_entries.sql`             | Fundação de ranking (`ranking_entries`: board+ciclo, score)     |
| V57    | `V57__create_daily_challenge.sql`             | Dinâmica 1: `daily_challenges` + bloco de questões + tentativas |
| V58    | `V58__add_ranking_tiebreak.sql`               | `ranking_entries.tiebreak` (desempate: velocidade) + índice de rank |
| V59    | `V59__create_survival_runs.sql`               | Dinâmica 3: `survival_runs` (Morte Súbita — 1 vida, ofensiva)   |
| V60    | `V60__create_marathon_sessions.sql`           | Dinâmica 2: `marathon_sessions` (Maratona — combos, endless)    |
| V61    | `V61__create_user_challenges.sql`             | Motor do aluno: `user_challenges` (progresso × meta × ciclo)    |
| V62    | `V62__seed_starter_challenges.sql`            | 5 metas iniciais (editáveis no admin) cobrindo os 4 goalTypes   |
| …      | (V63–V87: ver PROGRESSO.md)                   | V88 sem uso; o Play Billing (V86 na branch) entra como **V92**    |
| V89    | `V89__create_blog_posts.sql`                  | Blog público: `blog_posts` (sem seed)                           |
| V90    | `V90__create_analytics_events.sql`            | Medição de navegação: `analytics_events`                        |
| V91    | `V91__create_user_activity_days.sql`          | Calendário de recompensas corrido: dias de acesso × coleta (`user_activity_days`) |
| V102   | `V102__add_country_to_analytics_events.sql`   | País de acesso (`CF-IPCountry`) em `analytics_events.country`    |
| V103   | `V103__fix_google_play_product_ids.sql`       | Ids reais dos produtos do Play: `premium_monthly`/`premium_annual` |
| V104   | `V104__trilha_first_ad_delay_and_review_ads.sql` | Anúncios: 1º da Trilha após X questões/Y min, intersticial na Revisão de erros |

> **Nota de merge (2026-06-15):** o merge `feature/admin_module_backend` trouxe migrations com numeração colidindo. As duplicatas `convert_user_status`/`convert_subscription_status` da branch admin (V21/V22) foram removidas (idênticas às V23/V24 já aplicadas) e as migrations novas do admin renumeradas para V25–V28. A V22 de dados (FUVEST) foi perdida — só os dados restaram no banco local.

---

## Estrutura de scripts SQL

```
db/
├── SCRIPT_BD_TESTADO.sql           ← schema completo (V1–V12 consolidado)
├── import_inserts.sql               ← dados de questões ENEM 2025 (legado)
└── INSERT_USUARIO_TESTE.sql         ← cria usuário admin@teste.com / Admin@123

backend/scripts/data/                ← (vazio) o seed FUVEST 2026 Fase 1 foi perdido; re-importar via /admin/provas
```

---

## Passos para conectar ao Neon (produção)

1. Criar projeto no [neon.tech](https://neon.tech)
2. Obter a connection string **direta** (não use a pooler — incompatível com Hibernate)
3. Configurar variáveis de ambiente no servidor:
   ```env
   DATASOURCE_URL=jdbc:postgresql://ep-xxx.region.aws.neon.tech/DBNAME?sslmode=require
   DATASOURCE_USERNAME=...
   DATASOURCE_PASSWORD=...
   JWT_SECRET=...
   GOOGLE_CLIENT_ID=...
   CORS_ALLOWED_ORIGINS=https://seu-dominio.com
   SPRING_PROFILES_ACTIVE=prod
   R2_ACCOUNT_ID=...
   R2_ACCESS_KEY_ID=...
   R2_SECRET_ACCESS_KEY=...
   R2_BUCKET=answer-questions
   R2_PUBLIC_BASE_URL=https://cdn.seu-dominio.com
   ```
4. Em `prod`, Flyway aplica as migrations automaticamente ao subir
5. E-mail (`BrevoEmailProvider`) e pagamentos (`AsaasPaymentProvider`) já implementados: ativam ao preencher `BREVO_API_KEY` / `ASAAS_API_KEY`
6. Imagens das questões no Cloudflare R2: configure as variáveis `R2_*` e conecte um domínio custom à CDN do bucket
