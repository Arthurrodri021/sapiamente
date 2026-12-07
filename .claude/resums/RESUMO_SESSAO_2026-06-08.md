# Resumo da Sessão — 2026-06-08

## Contexto inicial

Esta sessão continuou a partir de uma anterior que atingiu o limite de contexto. O ponto de partida era:

- Fase 4 (MVP de Simulados) em andamento
- Backend Spring Boot + Frontend Angular rodando
- ENEM 2025 com 95 questões importadas no Neon (PostgreSQL)
- Problemas pendentes: gabarito errado, alternativas todas "A", pontuação incorreta

---

## Problemas resolvidos (primeira parte da sessão)

### 1. Pontuação incorreta (22.1% com gabarito correto)

**Causa raiz:** o gabarito fornecido na sessão anterior usava comparação de `UUID` (`answer_id < current`) para determinar qual letra era qual alternativa. UUIDs são aleatórios e não refletem ordem de inserção.

**Fix:** migration `V11__fix_answer_positions_and_labels.sql` que atualiza a tabela `answers` usando `ROW_NUMBER() OVER (PARTITION BY question_id ORDER BY created_at, ctid)`:
- Seta `position = 0,1,2,3,4` para cada grupo de alternativas
- Seta `label = A,B,C,D,E` na mesma ordem estável
- Após a migration, `@OrderBy("position ASC")` na entidade JPA passa a funcionar corretamente

---

### 2. Botão "Em Andamento" não aparecia de forma confiável

**Causa raiz:** `listExams()`, `listAttempts('IN_PROGRESS')` e `listAttempts('FINISHED')` corriam em paralelo, mas `loading = false` era setado só quando `listExams` completava. Se exams terminasse antes das tentativas, o template renderizava com `inProgressAttempt = null` e exibia "Nenhum simulado em andamento." Erros nas chamadas de attempts não tinham handler — ficavam silenciosos.

**Fix:** `simulados.component.ts` refatorado para usar `forkJoin` com `catchError` por stream. O `loading` só vai para `false` quando as 3 chamadas terminam (ou falham individualmente sem cancelar as outras).

---

### 3. Retomada de simulado não voltava de onde parou

**Três sub-bugs encadeados:**

**3a. `loadQuestion(1)` fixo:** ao retomar, o componente sempre carregava a questão 1.

**Fix:** novo endpoint `GET /api/attempts/{attemptId}/answers` que retorna `[{ questionNumber, selectedOptionId }]` de todas as respostas já enviadas. No `ngOnInit` do componente de execução, esse endpoint é sempre chamado:
- Se retorna dados → restaura o mapa `answers` (grade fica colorida corretamente) e navega para a primeira questão não respondida
- Se retorna vazio → `loadQuestion(1)` (tentativa nova)

**3b. `durationMinutes` não passado no `continueAttempt`:** o timer iniciava zerado ao retomar.

**Fix:** `durationMinutes` adicionado ao DTO `ExamSummaryDto` (backend) e à interface `ExamSummary` (frontend). O `continueAttempt` busca o exam da lista já carregada pelo `examId` e passa `exam?.durationMinutes` no estado da navegação.

**3c. Mapa `answers` não restaurado:** a grade de questões ficava toda cinza ao retomar, mesmo com questões já respondidas.

**Fix:** o mesmo endpoint `getAttemptAnswers` resolve este ponto — o mapa é populado antes do primeiro `loadQuestion`.

---

### 4. Pausar simulado com tempo preservado

**Funcionalidade nova:** botão "Pausar Simulado" que salva o tempo restante no banco e permite retomar do mesmo ponto.

**Backend:**
- Migration `V12__add_time_remaining_to_attempts.sql`: adiciona coluna `time_remaining_seconds INTEGER` na tabela `exam_attempts`
- Entidade `ExamAttempt`: campo `timeRemainingSeconds` mapeado
- DTO `PauseAttemptRequest`: `{ timeRemainingSeconds: int }`
- DTO `AttemptSummaryResponse`: campo `timeRemainingSeconds` (Integer, nullable) adicionado
- Endpoint `POST /api/attempts/{attemptId}/pause`: salva o tempo restante
- `AttemptService.pauseAttempt()`: valida ownership e status IN_PROGRESS

**Frontend:**
- `AttemptSummary` (model): campo `timeRemainingSeconds: number | null`
- `SimuladosService`: método `pauseAttempt(attemptId, timeRemainingSeconds)`
- `SimuladosComponent.continueAttempt`: passa `timeRemainingSeconds` no estado da navegação
- `SimuladoExecucaoComponent`:
  - `ngOnInit`: se `state.timeRemainingSeconds` está presente, `secsLeft` começa dali (não do total)
  - Sinal `pausing` para estado do botão
  - Método `pause()`: para o timer local, chama o endpoint, navega para `/simulados`
- Template: botão "Pausar Simulado" (estilo ghost) acima do "Finalizar Simulado"

**Comportamento:** se o usuário fechar o navegador sem pausar, o tempo não é salvo e ao retomar o timer reinicia do total. O botão Pausar é o mecanismo oficial.

---

## Problemas resolvidos (segunda parte da sessão)

### 5. Imagens das questões via Google Drive

**Contexto:** algumas questões possuem a tag `|img|CODIGO_DA_QUESTAO|/img|` no enunciado. As imagens correspondentes estavam em uma pasta do Google Drive com nome de arquivo igual ao `question_code` da questão.

**Solução escolhida:** integração via Service Account (sem API Key), com proxy pelo backend.

**Fluxo implementado:**

```
Questão no banco → tag |img|CODIGO|/img|
  → FormatTextPipe extrai o código
  → DriveImageService (frontend) busca URL no mapa pré-carregado
  → <img src="/api/images/file/{fileId}">
  → backend baixa do Drive autenticado (Service Account)
  → retorna bytes da imagem ao navegador
```

**Backend — arquivos criados/modificados:**
- `pom.xml`: dependências `google-api-services-drive` e `google-auth-library-oauth2-http`
- `DriveImageService.java`: carrega lista de arquivos da pasta Drive no `@PostConstruct`, guarda `code → fileId`; método `downloadFile(fileId)` para proxy
- `DriveImageController.java`:
  - `GET /api/images/map` → retorna `{ code: "/api/images/file/{fileId}" }` (URL do proxy, não do Drive)
  - `GET /api/images/file/{fileId}` → faz download autenticado e serve os bytes com cache de 1h
- `SecurityConfig.java`: `/api/images/map` e `/api/images/file/**` liberados sem autenticação
- `application-dev.yml`: variáveis `google.drive.credentials-path` e `google.drive.folder-id`
- `.env`: `GOOGLE_DRIVE_CREDENTIALS_PATH=./service-account.json` e `GOOGLE_DRIVE_FOLDER_ID`

**Conta de serviço:**
- E-mail: `answer-img@simulados-plataform.iam.gserviceaccount.com`
- Pasta do Drive compartilhada com a conta de serviço
- Arquivo de credenciais: `backend/service-account.json`

**Frontend — arquivos criados/modificados:**
- `DriveImageService` (novo): chama `/api/images/map` e mantém mapa em memória
- `app.config.ts`: `APP_INITIALIZER` carrega o mapa antes da primeira renderização
- `FormatTextPipe`: recebe `imageResolver` e substitui `|img|CODIGO|/img|` por `<img src="...">` ou badge `[imagem: CODIGO]` se não encontrado
- `jwt.interceptor.ts`: corrigido bug que tratava `http://localhost:8080` como URL externa e removia o token JWT de todas as requisições

---

### 6. Tela de Revisão de Simulado (componente separado)

**Componente novo:** `simulado-revisao` — tela completa de revisão pós-simulado, separada do componente de execução.

**Funcionalidades:**
- Coloração das alternativas: verde (correta), vermelho (errada), cinza (não respondida)
- Filtros: Todas / Só erros / Só acertos
- Grade de questões clicável com indicadores visuais por status
- Navegação Anterior/Próxima respeitando o filtro ativo
- Tags por alternativa: "Sua resposta ✓", "Correta", "Sua resposta ✕"
- Veredito da questão no topo com badge colorido
- Backend: `isCorrect` em `OptionResponse` — exposto apenas para tentativas com status `FINISHED`
- Rota: `/simulados/revisao/:attemptId`
- Botão "Revisar" na listagem de simulados finalizados

---

### 7. Botão de logout na topbar

**Funcionalidade:** ícone de sair no canto direito da topbar. Chama `auth.logout()` que limpa tokens e redireciona para o login.

---

### 8. Logo/mascote não aparecia na topbar

**Causa:** `angular.json` configurado apenas com a pasta `public/` como assets. As imagens estavam em `src/assets/`, que não estava mapeada.

**Fix:** adicionado bloco `{ glob: "**/*", input: "src/assets", output: "assets" }` no `angular.json`.

---

### 9. Dashboard e Perfil retornando 403

**Causa:** o interceptor JWT tinha a verificação `isExternal = req.url.startsWith('http://')`, que tratava `http://localhost:8080` como URL externa e não anexava o Bearer token.

**Fix:** removida a verificação `isExternal` — como o proxy do Drive é feito pelo backend, o frontend nunca chama URLs externas diretamente.

---

## Arquivos modificados / criados (sessão completa)

### Backend
| Arquivo | Ação |
|---|---|
| `db/migration/V11__fix_answer_positions_and_labels.sql` | CRIADO |
| `db/migration/V12__add_time_remaining_to_attempts.sql` | CRIADO |
| `entity/ExamAttempt.java` | campo `timeRemainingSeconds` |
| `dto/ExamListResponse.java` | campo `durationMinutes` em `ExamSummaryDto` |
| `dto/AttemptSummaryResponse.java` | campo `timeRemainingSeconds` |
| `dto/AttemptAnswerDetailResponse.java` | CRIADO |
| `dto/PauseAttemptRequest.java` | CRIADO |
| `repository/AttemptAnswerRepository.java` | método `findByAttemptId` |
| `ExamService.java` | inclui `duration` no mapeamento |
| `AttemptService.java` | `pauseAttempt()`, `getAttemptAnswers()`, `isCorrect` condicional |
| `AttemptController.java` | endpoints `/pause`, `/{id}/answers` |
| `dto/QuestionResponse.java` | `isCorrect` em `OptionResponse` |
| `modules/images/DriveImageService.java` | CRIADO — integração Drive com proxy |
| `modules/images/DriveImageController.java` | CRIADO — `/map` e `/file/{fileId}` |
| `config/SecurityConfig.java` | libera `/api/images/map` e `/api/images/file/**` |
| `pom.xml` | dependências Google Drive API |
| `application-dev.yml` | config `google.drive.*` |
| `.env` | variáveis `GOOGLE_DRIVE_*` |
| `service-account.json` | credencial da conta de serviço (não commitado) |

### Frontend
| Arquivo | Ação |
|---|---|
| `simulados.model.ts` | `durationMinutes`, `timeRemainingSeconds`, `AttemptAnswerDetail` |
| `simulados.service.ts` | `getAttemptAnswers()`, `pauseAttempt()` |
| `simulados.component.ts` | `forkJoin`, `continueAttempt` com tempo, botão Revisar |
| `simulados.component.html` | botão Revisar |
| `simulado-execucao.component.ts` | restaura estado, `pause()`, `isCorrect` exposto |
| `simulado-execucao.component.html` | botão "Pausar Simulado" |
| `simulado-revisao/` | CRIADO — componente completo de revisão |
| `shared/pipes/format-text.pipe.ts` | suporte a `|img|` com `imageResolver` |
| `core/services/drive-image.service.ts` | CRIADO — mapa de imagens do Drive |
| `app.config.ts` | `APP_INITIALIZER` para pré-carregar mapa |
| `app.routes.ts` | rota `/simulados/revisao/:attemptId` |
| `core/interceptors/jwt.interceptor.ts` | removido `isExternal`, corrigido 403 |
| `layout/topbar/topbar.component.html` | botão logout |
| `layout/topbar/topbar.component.scss` | estilo `.logout-btn` |
| `angular.json` | assets `src/assets` mapeado |
| `styles/_answer-theme.scss` | estilos da tela de revisão |
| `styles.scss` | variáveis `--wrong`, `--wrong-soft` |

---

## Estado das fases

| Fase | Status |
|---|---|
| Fase 0 — Organização | ✅ |
| Fase 1 — Fundação Técnica | ✅ |
| Fase 2 — Autenticação | ✅ |
| Fase 2.1 — Segurança | ⚠️ parcial |
| Fase 3 — Monetização (estrutura) | ✅ (gateway pendente) |
| Fase 4 — MVP de Simulados | ✅ concluído |
| Fase 5 — Correção e Desempenho | ❌ próxima |
| Fase 6 — Dashboard | ✅ visual (dados mock) |
| Fases 7–11 | ❌ |

---

## Próximos passos sugeridos

- **Fase 5:** estratégia de correção real (percentual simples → estimativa ENEM por dificuldade)
- Tela de resultado com breakdown por área/disciplina
- Histórico de tentativas com evolução de desempenho
- Migrar imagens do Google Drive para Cloudflare R2 (definitivo, Fase 10)
