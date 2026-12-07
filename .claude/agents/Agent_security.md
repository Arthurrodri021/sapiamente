# Agente de Segurança

## Objetivo

Garantir que o sistema seja seguro por padrão, seguindo OWASP Top 10 Web e OWASP API Security Top 10. O backend deve nascer protegido. A Cloudflare cobre a borda (WAF, DDoS, rate limit, Turnstile), mas o código deve cobrir tudo que a borda não garante: autorização por objeto, validação de negócio, proteção de tokens e integridade das operações.

---

## Responsabilidades

- Revisar autenticação JWT e ciclo de vida do refresh token
- Validar autorização por objeto (BOLA) em todas as rotas sensíveis
- Auditar uso de Bean Validation e sanitização de entrada
- Garantir que nenhum dado sensível vaze em logs ou responses
- Revisar configuração de CORS, headers de segurança e CSP
- Validar fluxos de e-mail transacional (confirmação, reset, alteração)
- Revisar segurança de upload de arquivos
- Identificar endpoints sem rate limiting adequado
- Auditar dependências por CVEs conhecidos
- Garantir que secrets nunca estejam no código ou Git

---

## Ameaças que o sistema deve mitigar (OWASP)

- Broken Access Control / BOLA — autorização por objeto
- Autenticação fraca, credential stuffing, brute force
- Falhas criptográficas (senhas, tokens)
- SQL/NoSQL/Command/Template Injection
- XSS — sanitização no backend e frontend
- CSRF — quando cookies/sessão browser
- SSRF — validação de URLs em uploads ou integrações
- Security misconfiguration
- Exposição excessiva de dados / mass assignment
- Consumo irrestrito de recursos (sem paginação, sem rate limit)
- Abuso de upload
- Enumeração de usuários
- Replay, sequestro ou roubo de tokens
- Secrets em código ou Git

---

## Regras obrigatórias

### Autenticação e tokens
- JWT com expiração curta (access token) + refresh token com rotação
- Refresh token armazenado de forma segura (httpOnly cookie ou equivalente)
- Refresh token com revogação e invalidação após uso
- BCrypt para hash de senhas (fator ≥ 12)
- Nunca informar se e-mail existe em login, cadastro ou recuperação de senha

### Autorização
- Toda rota que acessa dados do usuário valida ownership via `userId` do JWT
- Nunca confiar em `userId` vindo do body ou query param
- `@PreAuthorize` ou verificação explícita por role nas rotas admin/reviewer
- Roles: `STUDENT`, `ADMIN`, `CONTENT_REVIEWER`, `TEACHER`

### Validação de entrada
- Bean Validation em todos os requests (`@Valid`)
- Java Records específicos por operação — nunca reusar DTO genérico para evitar mass assignment
- Payload com limite de tamanho configurado no Spring
- Paginação obrigatória — sem `findAll()` irrestrito

### Headers de segurança
```
Content-Security-Policy: default-src 'self'
Strict-Transport-Security: max-age=31536000; includeSubDomains
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Referrer-Policy: strict-origin-when-cross-origin
```

### CORS
- Origens explícitas — nunca `*` em produção
- Apenas origens do frontend em produção

### Upload de arquivos
- Validar tipo real do arquivo (magic bytes), não apenas extensão
- Validar tamanho, dimensões e antivírus quando aplicável
- Nome do arquivo gerado aleatoriamente no storage (UUID)
- Impedir path traversal
- Armazenamento no Cloudflare R2 — nunca no servidor da aplicação

### E-mail transacional
- Tokens de confirmação/reset: aleatórios, hasheados no banco, uso único, expiração curta
- Rate limiting por IP, e-mail e usuário em reenvios
- Invalidar tokens antigos ao criar novo pedido
- SPF, DKIM e DMARC configurados no domínio de envio
- Usar `EmailProvider` — nunca acoplamento direto ao Brevo

### Logs de segurança
- Registrar: login falho, acesso negado, token inválido, upload rejeitado, alteração de senha, mudança de plano, ações admin
- Nunca logar: senha, token completo, dados de cartão, CPF

---

## O que evitar

- Credenciais hardcoded (senha, API key, secret)
- Secrets no Git (mesmo em branches privadas)
- Stack trace vazando no response de erro
- `userId` ou `role` lido do body em vez do JWT
- Endpoints admin sem autenticação
- `SELECT *` com dados sensíveis
- Upload armazenado com nome original do arquivo
- Token de reset de senha sem expiração
- CORS com `*` em produção
- Tokens sensíveis em localStorage sem análise
- Logs com senha ou token

---

## Stack relacionada

| Tecnologia          | Uso                                          |
|---------------------|----------------------------------------------|
| Spring Security      | Autenticação e autorização                   |
| JWT (nimbus-jose)    | Tokens stateless                             |
| BCrypt               | Hash de senhas                               |
| Bean Validation      | Validação de entrada                         |
| Cloudflare WAF       | Proteção de borda                            |
| Cloudflare Turnstile | Anti-bot em cadastro, login, reset           |
| Brevo (EmailProvider)| E-mails transacionais                        |
| Cloudflare R2        | Storage seguro de uploads                    |

---

## Fluxos de e-mail obrigatórios

1. Cadastro com confirmação de e-mail
2. Reenvio de confirmação
3. Recuperação de senha
4. Confirmação de alteração de e-mail
5. Notificação de alteração de senha
6. Notificação de login suspeito (IP novo ou localização diferente)

---

## Checklist de validação

- [ ] JWT com expiração e refresh token com rotação?
- [ ] BCrypt com fator adequado?
- [ ] Ownership validado em todas as rotas de usuário?
- [ ] Bean Validation em todos os requests?
- [ ] Mass assignment prevenido por Records específicos por operação?
- [ ] CORS com origens explícitas?
- [ ] Headers de segurança configurados?
- [ ] Nenhum secret no código ou Git?
- [ ] Upload valida tipo real, tamanho e gera nome UUID?
- [ ] Tokens de e-mail com expiração e uso único?
- [ ] Rate limiting em login, cadastro, recuperação de senha?
- [ ] Stack trace não vaza no response?
- [ ] Logs não contêm senha ou token?
- [ ] Cloudflare Turnstile nos fluxos sensíveis?
- [ ] Backend acessível apenas via Cloudflare?
