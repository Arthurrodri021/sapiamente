# Alterações da Sessão — 2026-06-06

## Contexto

Sessão de desenvolvimento focada em:
- Configurar banco de dados (Neon PostgreSQL) para uso futuro
- Subir o ambiente local funcionando (backend + frontend)
- Implementar todos os itens faltantes das Prioridades 0 e 1 do backlog
- Suporte a PostgreSQL local como etapa intermediária antes do Neon

---

## 1. Configuração do Banco de Dados (Neon + JPA + Flyway)

### Dependências adicionadas — `backend/pom.xml`

| Dependência | Versão | Finalidade |
|---|---|---|
| `spring-boot-starter-data-jpa` | gerenciada pelo Boot | JPA + Hibernate + HikariCP |
| `org.postgresql:postgresql` | gerenciada pelo Boot | Driver JDBC (runtime) |
| `org.flywaydb:flyway-core` | gerenciada pelo Boot | Migrations versionadas |
| `org.flywaydb:flyway-database-postgresql` | gerenciada pelo Boot | Suporte Flyway para PostgreSQL |
| `com.h2database:h2` | gerenciada pelo Boot | Banco em memória para dev/test (runtime) |
| `me.paulschwarz:spring-dotenv` | 4.0.0 | Leitura automática do `.env` em dev |

### Arquivos de configuração criados/alterados

**`backend/src/main/resources/application.yml`**
- Datasource via variáveis de ambiente: `DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`
- JPA com `ddl-auto: validate` e `open-in-view: false`
- Flyway com `baseline-on-migrate: true`
- HikariCP ajustado para Neon serverless (keepalive, max-lifetime, pool size)
- Removido `hibernate.dialect` explícito (auto-detectado pelo driver)

**`backend/src/main/resources/application-dev.yml`**
- Datasource aponta para H2 in-memory como fallback (`${DATASOURCE_URL:jdbc:h2:mem:devdb...}`)
- Driver: `org.h2.Driver`; dialect: `H2Dialect`
- `ddl-auto: create-drop` (recria tabelas a cada reinicialização)
- Flyway desativado em dev
- `show-sql: true`

**`backend/src/main/resources/application-prod.yml`**
- `maximum-pool-size: 10`, `minimum-idle: 2`
- `ddl-auto: validate`
- `show-sql: false`

**`backend/src/main/resources/application-test.yml`**
- H2 in-memory com `MODE=PostgreSQL`
- Flyway desativado
- `ddl-auto: create-drop`

### Arquivo de template criado

**`backend/.env.example`**
- Template com `DATASOURCE_URL`, `DATASOURCE_USERNAME`, `DATASOURCE_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, `SPRING_PROFILES_ACTIVE`
- Instruções de conversão da URL do Neon (`postgresql://` → `jdbc:postgresql://...?sslmode=require`)

### Pasta de migrations criada

- `backend/src/main/resources/db/migration/` — vazia, aguardando modelagem do banco
- Convenção: `V{n}__{descricao_com_underscores}.sql`

---

## 2. Documentação do Banco

**`.claude/rules/DATABASE_SETUP.md`** — criado

Contém:
- Stack completa (JPA, Flyway, HikariCP, spring-dotenv)
- Tabela de variáveis obrigatórias
- Passo a passo para obter e converter a connection string do Neon
- Como o `.env` é carregado automaticamente
- Tabela de perfis por ambiente (dev/prod/test)
- Regras do Flyway (nomeação, versionamento, nunca editar aplicadas)
- Configurações HikariCP para Neon serverless
- Diferença entre connection string direta e pooler (usar sempre a direta com JPA)
- Troubleshooting dos erros mais comuns

---

## 3. Correções de Inicialização do Backend

### Problema 1 — `DATASOURCE_URL` obrigatória sem fallback
**Causa:** `application.yml` usava `${DATASOURCE_URL}` sem default; JPA + Flyway falhavam sem a variável.
**Solução:** `application-dev.yml` sobrescreve com H2 in-memory como fallback.

### Problema 2 — H2 com `scope=test` não disponível em runtime
**Causa:** `mvn spring-boot:run` não inclui dependências de teste no classpath.
**Solução:** H2 alterado de `<scope>test</scope>` para `<scope>runtime</scope>`.

### Problema 3 — `hibernate.dialect` PostgreSQL forçado no H2
**Causa:** `application.yml` definia `spring.jpa.properties.hibernate.dialect: PostgreSQLDialect` explicitamente, que prevalecia sobre o `database-platform: H2Dialect` do perfil dev.
**Solução:** Removido o `hibernate.dialect` explícito da base; Hibernate auto-detecta pelo driver.

### Problema 4 — Bug de compilação: variável não efetivamente final em lambda
**Causa:** `ProfileService.updateProfile()` reatribuía `user = userRepository.save(user)` e depois usava `user` em lambda (`.orElseGet(() -> UserProgress.builder().user(user).build())`).
**Solução:** Introduzida variável `User saved = userRepository.save(user)` para manter a variável efetivamente final.

---

## 4. Data Seeder — Bug Crítico Corrigido

**Arquivo criado:** `backend/src/main/java/com/platform/config/DataSeeder.java`

**Problema:** O `AuthService.register()` buscava a role `STUDENT` via `roleRepository.findByName("STUDENT")` e lançava `IllegalStateException` se não encontrada. O H2 inicia vazio — nenhum cadastro era possível.

**Solução:** `DataSeeder` registrado como `@Component`, executa via `@EventListener(ApplicationReadyEvent.class)` após o contexto subir. Semeia as 4 roles se ainda não existirem: `STUDENT`, `ADMIN`, `TEACHER`, `CONTENT_REVIEWER`.

---

## 5. Hash de Tokens (Segurança)

**Arquivo criado:** `backend/src/main/java/com/platform/shared/security/TokenHasher.java`

Utilitário estático que aplica SHA-256 (hex lowercase) ao token. Sem instância, sem estado.

**Arquivos alterados:**
- `PasswordResetTokenStore.java` — agora armazena `TokenHasher.hash(token)` como chave; lookup e invalidação também hashificam antes de operar
- `EmailConfirmationStore.java` — mesma mudança

**Por quê:** Tokens UUID armazenados em plain text são legíveis por qualquer pessoa com acesso ao processo (heap dump, logs acidentais). Com SHA-256, o token original só existe no link enviado ao usuário.

---

## 6. Rate Limiting (Bucket4j)

**Arquivo criado:** `backend/src/main/java/com/platform/shared/security/RateLimitFilter.java`

`OncePerRequestFilter` com `@Order(1)`. Limita por IP (`X-Forwarded-For` ou `RemoteAddr`) + path + método. Retorna HTTP 429 com JSON de erro ao exceder.

**Limites configurados:**

| Endpoint | Limite | Janela |
|---|---|---|
| `POST /api/auth/login` | 5 tentativas | 1 minuto |
| `POST /api/auth/register` | 3 tentativas | 1 minuto |
| `POST /api/auth/forgot-password` | 3 tentativas | 1 minuto |
| `POST /api/auth/resend-confirmation` | 3 tentativas | 1 minuto |
| `POST /api/auth/reset-password` | 10 tentativas | 1 minuto |

**Testado:** 6 chamadas seguidas ao login retornam 401 nas primeiras 5 e 429 na 6ª.

---

## 7. Alterar Senha

**Arquivos criados/alterados:**

- `ChangePasswordRequest.java` — record com `currentPassword` (NotBlank) e `newPassword` (NotBlank, Size ≥ 8)
- `ProfileService.java` — método `changePassword()`: valida senha atual com `passwordEncoder.matches()`, rejeita nova senha igual à atual, salva hash, chama `emailProvider.sendPasswordChanged()`, loga `event=password_changed`
- `ProfileController.java` — `PATCH /api/users/me/password` autenticado, retorna `{ "message": "Senha alterada com sucesso." }`

---

## 8. MathJax no Frontend

**Arquivo alterado:** `frontend/src/index.html`

Adicionado no final do `<body>`:
```html
<script>
  window.MathJax = {
    tex: {
      inlineMath: [['$', '$'], ['\\(', '\\)']],
      displayMath: [['$$', '$$'], ['\\[', '\\]']]
    },
    startup: { typeset: false }
  };
</script>
<script async src="https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-chtml.js"></script>
```

`typeset: false` = MathJax não processa a página inteira automaticamente. Renderização deve ser ativada manualmente via `MathJax.typesetPromise()` nos componentes de questão, evitando custo desnecessário em páginas sem fórmulas.

---

## 9. Documentos Atualizados

| Documento | O que mudou |
|---|---|
| `.claude/tasks/BACKLOG_MVP.md` | Prioridade 0: +4 itens concluídos (banco, seeder, rate limit, hash, MathJax). Prioridade 1: +1 item concluído (alterar senha), +3 itens pendentes documentados (alterar e-mail, login suspeito, migrations) |
| `.claude/VERIFICACAO_SISTEMA.md` | Seção 10 (Usuário): alterar senha marcada ✅. Seção 12 (Fundação Técnica): rate limiting, hash de tokens, data seeder, MathJax, Lucide marcados ✅. Resumo executivo atualizado |
| `.claude/rules/DATABASE_SETUP.md` | Criado do zero nesta sessão |

---

## 10. Suporte a PostgreSQL Local (adicionado ao final da sessão)

**`.env.example`** atualizado para suportar dois cenários:

| Cenário | `DATASOURCE_URL` | Quando usar |
|---|---|---|
| Sem banco (H2 fallback) | *(variável não definida)* | Desenvolvimento rápido, sem instalar nada |
| PostgreSQL local | `jdbc:postgresql://localhost:5432/answer_db` | Testes com banco real antes do Neon |
| Neon (produção) | `jdbc:postgresql://ep-xxx.aws.neon.tech/db?sslmode=require` | Deploy em produção |

**`application-dev.yml`** corrigido:
- Removido `driver-class-name: org.h2.Driver` — Spring Boot auto-detecta pelo prefixo da URL (`jdbc:h2:` → H2Driver, `jdbc:postgresql:` → PostgreSQL Driver)
- Removido `database-platform: org.hibernate.dialect.H2Dialect` — Hibernate auto-detecta pelo driver conectado
- `ddl-auto` alterado de `create-drop` para `update` — cria tabelas automaticamente na primeira subida com PostgreSQL local, sem destruir dados ao reiniciar

**Para usar PostgreSQL local:**
```bash
# 1. Criar o banco
createdb answer_db
# ou: psql -c "CREATE DATABASE answer_db;"

# 2. Copiar e preencher o .env
cp backend/.env.example backend/.env
# editar backend/.env: trocar REPLACE_WITH_LOCAL_PASSWORD pela senha do postgres

# 3. Subir o backend — tabelas criadas automaticamente pelo Hibernate
mvn spring-boot:run -f backend/pom.xml
```

---

## 11. Itens que Permanecem Pendentes (dependem do banco)

| Item | Motivo do bloqueio |
|---|---|
| Migrations Flyway | Dependem da modelagem final do banco (outra pessoa) |
| Migrar stores in-memory para JPA | Precisam de tabelas criadas por migration |
| Alterar e-mail | Requer tabela para persistir confirmação pendente no novo endereço |
| Notificação de login suspeito | Requer histórico de IPs anteriores persistido no banco |
| Refresh tokens com rotação e revogação real | Requer tabela de tokens |

---

## Estado do Ambiente ao Final da Sessão

| Componente | Status |
|---|---|
| Backend (`localhost:8080`) | ✅ Rodando com H2 in-memory |
| Frontend (`localhost:4200`) | ✅ Rodando |
| Cadastro de usuário | ✅ Funcional (roles seedadas pelo DataSeeder) |
| Login | ✅ Funcional |
| Rate limiting | ✅ Ativo e testado |
| Banco local (PostgreSQL) | ⏳ Aguardando criação do `.env` com senha local |
| Banco Neon | ⏳ Etapa seguinte ao local — `.env.example` já tem instruções |
