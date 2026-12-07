# Progresso — Fase 2: Autenticação Completa

**Data de conclusão:** Junho de 2026  
**Stack:** Java 21 + Spring Boot 3.4 (backend) · Angular 17 (frontend) · PostgreSQL / Neon

---

## O que foi entregue

### Fase 0 — Organização
- Estrutura de pastas do backend e frontend definida
- Documentação base criada (contratos de API, decisões de produto, roadmap, design system, entidades sugeridas, regras de correção)
- Backlog do MVP montado

### Fase 1 — Fundação Técnica

**Backend:**
- Java 21 + Spring Boot 3.4 com arquitetura modular por domínio
- Spring Security + JWT (access token 1h + refresh token 7d)
- Swagger / OpenAPI em `/swagger-ui.html`
- Validação com Bean Validation + tratamento global de exceções
- Java Records para todos os contratos de request/response
- CORS restrito a origens explícitas
- Headers de segurança: HSTS, CSP, X-Content-Type-Options, Referrer-Policy, COOP
- Rate limiting base com Bucket4j
- Logs estruturados com Logstash
- Perfis `dev`, `test`, `prod`
- Flyway para migrations versionadas
- HikariCP configurado para Neon (serverless PostgreSQL)
- Virtual Threads habilitados (`spring.threads.virtual.enabled: true`)
- DatabaseWarmup: ping no banco ao subir para evitar timeout no cold start do Neon

**Frontend:**
- Angular 17 com standalone components, Signals e RxJS
- Rotas com lazy loading + guards de autenticação
- Interceptor JWT automático (anexa e renova token)
- Layout base: sidebar + topbar
- Design system completo via CSS variables (paleta teal/navy, tipografia Roboto)
- TailwindCSS + Angular Material
- NotificationService com Signals para feedback inline

---

### Fase 2 — Autenticação Completa

#### Cadastro
- Formulário com validações (nome, e-mail, senha mínima 8 chars, data de nascimento opcional)
- Após cadastro: tela "Verifique seu e-mail" com o endereço cadastrado
- Nenhum redirecionamento para login — o usuário só entra ao confirmar o e-mail

#### Confirmação de e-mail
- Token UUID gerado no cadastro, hashed com SHA-256 e armazenado em memória (24h de validade)
- Token de uso único: invalidado imediatamente após confirmação
- Ao confirmar: login automático (backend retorna tokens JWT) → redirecionamento direto para o dashboard
- O usuário nunca precisa digitar senha após clicar no link de confirmação

#### Login
- Bloqueio hard: login recusado com mensagem clara se e-mail não confirmado
- Mensagem de erro distingue 403 (e-mail não confirmado) de credenciais inválidas
- Após login: redirect para `/dashboard`

#### Logout
- Limpa access token e refresh token do localStorage
- Redireciona para `/auth/login`

#### Recuperação de senha
- Solicitação via e-mail com proteção anti-enumeração (mesma resposta para e-mail existente ou não)
- Token de reset com expiração de 1h, hashed e de uso único
- Após reset: e-mail de notificação de senha alterada
- Redirect automático para login após redefinição

#### Alteração de e-mail (autenticado)
- Fluxo: usuário informa novo e-mail + senha atual → token enviado ao novo e-mail → confirmação → atualização
- Anti-enumeração: mesma resposta independente do e-mail informado existir ou não
- E-mail de notificação enviado ao endereço antigo após confirmação

#### Refresh token
- Renovação automática pelo interceptor Angular quando o access token expira
- Logout automático se o refresh também estiver expirado

#### Google OAuth
- Login e cadastro via "Entrar com Google" nas telas de login e registro
- Verificação do ID token do Google no backend usando Nimbus JWT + JWKS do Google
- Validação de audience (Client ID) e issuer (`accounts.google.com`)
- Conta nova via Google: criada automaticamente com e-mail já verificado
- Conta existente via Google: entra normalmente sem precisar de senha
- Sem dependência de biblioteca npm extra no frontend (usa Google Identity Services via script tag)

#### Roles
- `STUDENT` atribuída automaticamente no cadastro
- Estrutura preparada para `ADMIN`, `CONTENT_REVIEWER`, `TEACHER`

---

## Arquitetura de e-mail

Interface interna `EmailProvider` com dois tipos de implementação:

| Implementação | Perfil | Comportamento |
|---|---|---|
| `MockEmailProvider` | `dev` / `test` | Loga o link no shell do backend |
| `BrevoEmailProvider` | `prod` | (a implementar) Envia e-mail real via Brevo |

Tipos de e-mail implementados:
- Confirmação de cadastro (com link)
- Boas-vindas
- Recuperação de senha (com link)
- Notificação de senha alterada
- Notificação de login suspeito
- Verificação de alteração de e-mail (com link)
- Notificação de e-mail alterado

---

## Segurança implementada

- Tokens de confirmação e reset: SHA-256, uso único, expiração curta
- Proteção anti-enumeração em todos os fluxos públicos
- Login bloqueado sem e-mail confirmado
- CORS restrito a origens conhecidas
- Headers: HSTS, CSP, X-Content-Type-Options, Referrer-Policy, COOP (`same-origin-allow-popups`)
- Refresh token com rotação e expiração
- Google ID token validado com audience check no backend
- Logs de auditoria: `user_registered`, `user_login`, `email_confirmed`, `password_reset`, `google_login`, `user_registered_google`

---

## Variáveis de ambiente necessárias

```env
DATASOURCE_URL=jdbc:postgresql://...?sslmode=require
DATASOURCE_USERNAME=...
DATASOURCE_PASSWORD=...
JWT_SECRET=...
GOOGLE_CLIENT_ID=...
CORS_ALLOWED_ORIGINS=http://localhost:4200
SPRING_PROFILES_ACTIVE=dev
```

---

## O que vem a seguir (Fase 3+)

- [ ] Integração com Brevo para e-mails reais em produção
- [ ] Integração com Asaas para pagamentos e assinaturas
- [ ] Tela de planos e upgrade
- [ ] MVP de simulados (listagem, início, respostas, resultado)
- [ ] Dashboard completo com XP, streak e progresso
