# Resumo de Contexto — Plataforma de Simulados

> Use este documento para retomar o projeto em uma nova sessão.  
> Última atualização: 2026-06-05

---

## O que é o projeto

Plataforma de simulados gamificada, foco inicial em ENEM. Três superfícies:
- **Web** — Angular 21 (em desenvolvimento)
- **Backend** — Java 21 + Spring Boot 3 (em desenvolvimento)
- **Mobile** — Flutter (planejado para após o MVP web)

---

## Estado atual — O que está pronto

### Backend (`C:\Users\arthu\projeto Answer\backend\`)
- Spring Boot 3.4.1, Java 21, Maven
- Rodando em **http://localhost:8080**
- Autenticação JWT (access token 1h + refresh token 7d)
- Endpoints funcionando:
  - `POST /api/auth/register`
  - `POST /api/auth/login`
  - `POST /api/auth/refresh`
  - `GET /api/dashboard/me` (protegido, dados mockados)
- Usuários armazenados **em memória** (`ConcurrentHashMap`) — temporário até PostgreSQL ser modelado por terceiro
- Rate limiting (Bucket4j), CORS, headers de segurança, logs estruturados (Logstash)
- Swagger disponível em `/swagger-ui.html`

### Frontend (`C:\Users\arthu\projeto Answer\frontend\`)
- Angular 21, standalone components, Signals, RxJS
- Rodando em **http://localhost:4200**
- TailwindCSS v3 + Angular Material 21
- **Design system aplicado** conforme mockups (`Image/Desktop Web/`) e `SKILL_color.md`

#### Telas prontas
| Tela | Rota | Estado |
|------|------|--------|
| Login | `/auth/login` | ✅ Funcional |
| Cadastro | `/auth/register` | ✅ Funcional |
| Dashboard (Home) | `/dashboard` | ✅ Com dados mock |
| Simulados | `/simulados` | ⚠️ Placeholder |
| Ranking | `/ranking` | ⚠️ Placeholder |
| Perfil | `/perfil` | ⚠️ Placeholder |

#### Layout
- Navbar horizontal no topo (substituiu sidebar por decisão de design)
- Navbar gamificada: logo navy + tabs de navegação + card do usuário (XP, nível, MOEDAS)
- Background da página: `#DCEDEA` (sage-green/panel-bg)
- Cards: `#EAF7F6` com borda `#D7E3E1`

---

## Paleta de cores ativa (SKILL_color.md)

```
Navbar:        linear-gradient(#006D73 → #00525C)
Botões:        linear-gradient(#15908A → #087B7D)
Card headers:  linear-gradient(#00A783 → #007C76)
Verde ativo:   #39C66B
Dourado/moedas: #D39A3A / #F2B544
Cards bg:      #EAF7F6
Page bg:       #DCEDEA
```

---

## Arquitetura do frontend

```
src/app/
├── core/
│   ├── services/auth.service.ts       ← JWT, login, register, logout, Signal currentUser
│   ├── interceptors/jwt.interceptor.ts ← Bearer token + auto-refresh em 401
│   └── guards/auth.guard.ts            ← Redireciona para /auth/login
├── layout/
│   ├── main-layout/                    ← Shell: navbar + router-outlet
│   └── topbar/                         ← Navbar gamificada completa
└── modules/
    ├── auth/login/                     ← Tela de login
    ├── auth/register/                  ← Tela de cadastro
    ├── dashboard/                      ← Home com dados mock do backend
    ├── simulados/                      ← Placeholder
    ├── ranking/                        ← Placeholder
    └── perfil/                         ← Placeholder
```

---

## Arquitetura do backend

```
src/main/java/com/platform/
├── config/SecurityConfig.java          ← CORS, JWT filter, headers segurança
├── shared/
│   ├── security/
│   │   ├── UserDetailsServiceImpl.java ← IN-MEMORY (temporário)
│   │   ├── JwtService.java
│   │   └── JwtAuthenticationFilter.java
│   └── exception/GlobalExceptionHandler.java
└── modules/
    ├── auth/                           ← Register, Login, Refresh
    └── dashboard/                      ← GET /dashboard/me (mock)
```

---

## Decisões técnicas importantes

| Decisão | Detalhe |
|---------|---------|
| DB ainda não conectado | Modelagem por terceiro; backend usa `ConcurrentHashMap` em memória |
| Java Records | Todos os DTOs são Records (request/response) |
| Sidebar removida | Substituída por navbar horizontal conforme mockups |
| Fonte | Roboto (primária) + Inter (fallback) |
| Paleta | Aplicada via `SKILL_color.md` — verde-azulado escuro como identidade |
| Gateway de pagamento | Asaas (MVP), abstraído via `PaymentProvider` |
| Storage de imagens | Cloudflare R2 + CDN (a implementar) |
| Email | Brevo via `EmailProvider` (a implementar) |

---

## Documentos de referência no projeto

| Arquivo | Localização | Conteúdo |
|---------|-------------|----------|
| `Agent_uiux.md` | `.claude/agents/` | Especificação visual completa extraída dos mockups |
| `SKILL_color.md` | `.claude/skills/` | Paleta de cores e gradientes do sistema |
| `BACKLOG_MVP.md` | `.claude/tasks/` | Backlog com tarefas marcadas |
| `ROADMAP.md` | `Arquivos md/` | Fases 0–11 do projeto |
| `CONTRATOS_INICIAIS_API.md` | `.claude/rules/` | Contratos REST de todas as entidades |
| `DESIGN_SYSTEM.md` | `.claude/rules/` | Tokens, tipografia, bibliotecas |
| `DECISOES_PRODUTO.md` | `.claude/rules/` | Decisões de produto e infra |
| `ENTIDADES_SUGERIDAS.md` | `.claude/rules/` | Modelo de dados esperado |

---

## Próximos passos sugeridos (por prioridade)

1. **Completar Prioridade 1 — Auth restante**
   - Recuperação de senha (endpoint + tela + integração Brevo)
   - Confirmação de e-mail
   - Tela de perfil básico (nome, email, nível, XP)

2. **Prioridade 3 — Dashboard restante**
   - Espaço para anúncios no plano gratuito (coluna discreta)

3. **Prioridade 4 — Tela de Simulados**
   - Listar simulados (dados mockados → depois real)
   - Tela de questão com timer, alternativas, grade lateral

4. **Prioridade 2 — Monetização**
   - Tela de planos
   - Integração Asaas

5. **Conectar ao PostgreSQL** (quando o modelo de banco estiver pronto)

---

## Como rodar localmente

```bash
# Backend
cd "C:\Users\arthu\projeto Answer\backend"
mvn spring-boot:run
# Sobe em http://localhost:8080

# Frontend
cd "C:\Users\arthu\projeto Answer\frontend"
npx ng serve
# Sobe em http://localhost:4200
```

---

## Observações para retomar

- O servidor Angular provavelmente já está rodando em background (porta 4200 ocupada).
- Login de teste: qualquer email/senha cadastrado via `/auth/register` funciona (armazenamento em memória — reiniciar o backend apaga os usuários).
- Não há banco de dados ainda; toda persistência é em memória.
- O design foi aprovado pelo usuário e está sendo refinado incrementalmente.
