# Configuração do Banco de Dados

## Visão geral

- **Banco:** PostgreSQL hospedado no [Neon](https://neon.tech) (serverless)
- **ORM:** Spring Data JPA + Hibernate
- **Migrations:** Flyway
- **Pool de conexões:** HikariCP (embutido no Spring Boot)
- **Testes:** H2 in-memory (perfil `test`) — sem dependência do Neon

---

## Dependências no pom.xml

```xml
spring-boot-starter-data-jpa   <!-- JPA + Hibernate + HikariCP -->
org.postgresql:postgresql       <!-- driver JDBC -->
org.flywaydb:flyway-core        <!-- migrations versionadas -->
org.flywaydb:flyway-database-postgresql
com.h2database:h2 (test)        <!-- banco em memória para testes -->
me.paulschwarz:spring-dotenv    <!-- lê .env automaticamente no dev -->
```

---

## Variáveis de ambiente obrigatórias

| Variável             | Descrição                              |
|----------------------|----------------------------------------|
| `DATASOURCE_URL`     | JDBC URL completa com `sslmode=require`|
| `DATASOURCE_USERNAME`| Usuário do banco                       |
| `DATASOURCE_PASSWORD`| Senha do banco                         |
| `JWT_SECRET`         | Secret para assinar tokens JWT         |

O arquivo `backend/.env.example` tem o template. Copie para `backend/.env` e preencha.

---

## Como obter a connection string no Neon

1. Acesse [neon.tech](https://neon.tech) → seu projeto → **Connection Details**
2. Copie a connection string no formato `postgresql://`:

```
postgresql://USER:PASSWORD@ep-xxx.REGION.aws.neon.tech/DBNAME
```

3. Converta para JDBC:
   - Adicione `jdbc:` no início
   - Remova `USER:PASSWORD@` do host
   - Adicione `?sslmode=require` no final

```
jdbc:postgresql://ep-xxx.REGION.aws.neon.tech/DBNAME?sslmode=require
```

4. Preencha `.env`:

```env
DATASOURCE_URL=jdbc:postgresql://ep-xxx.REGION.aws.neon.tech/DBNAME?sslmode=require
DATASOURCE_USERNAME=USER
DATASOURCE_PASSWORD=PASSWORD
```

---

## Como o .env é carregado

A dependência `spring-dotenv` (me.paulschwarz) lê automaticamente o arquivo `backend/.env` ao subir a aplicação. Não é necessário nenhum script ou configuração adicional.

O `.env` **nunca deve ser commitado** — já está listado no `.gitignore` raiz.

---

## Perfis de banco por ambiente

| Perfil  | Banco                  | Flyway   | ddl-auto    | show-sql |
|---------|------------------------|----------|-------------|----------|
| `dev`   | Neon (via .env)        | ativado  | `none`      | `true`   |
| `prod`  | Neon (via env vars VPS)| ativado  | `validate`  | `false`  |
| `test`  | H2 in-memory           | desativado| `create-drop`| `false` |

O perfil ativo é controlado pela variável `SPRING_PROFILES_ACTIVE` (default: `dev`).

---

## Migrations (Flyway)

Localização: `backend/src/main/resources/db/migration/`

Convenção de nomes obrigatória:
```
V{versao}__{descricao_com_underscores}.sql
```

Exemplos:
```
V1__create_users.sql
V2__create_roles.sql
V3__add_email_verified_at_to_users.sql
```

Regras:
- Migrations já aplicadas **nunca devem ser editadas** — crie uma nova
- Flyway aplica automaticamente ao subir a aplicação
- `baseline-on-migrate: true` garante que um banco já existente seja adotado sem erro
- Em `dev`, se quiser recriar o schema do zero: apague o banco no Neon e deixe as migrations rodarem novamente

---

## HikariCP — configurações Neon

O Neon é serverless (escala para zero). Configurações importantes:

```yaml
datasource:
  hikari:
    maximum-pool-size: 5        # conservador para free tier
    minimum-idle: 1
    connection-timeout: 30000   # 30s — Neon pode demorar no cold start
    idle-timeout: 600000        # 10min
    max-lifetime: 1800000       # 30min — abaixo do timeout do Neon
    keepalive-time: 60000       # mantém conexão viva
```

Em produção (`prod`), `maximum-pool-size` sobe para 10 e `minimum-idle` para 2.

---

## Dois tipos de connection string no Neon

O Neon oferece duas URLs para o mesmo banco:

| Tipo       | Host                                      | Uso recomendado          |
|------------|-------------------------------------------|--------------------------|
| **Direta** | `ep-xxx.REGION.aws.neon.tech`             | Aplicação (JPA + Flyway) |
| **Pooler** | `ep-xxx-pooler.REGION.aws.neon.tech`      | Lambdas/Edge functions   |

Use sempre a **direta** com Spring Boot. O pgBouncer no modo transaction (usado pelo pooler do Neon) não é compatível com prepared statements do Hibernate.

---

## Adicionar entidades JPA

Quando a modelagem do banco estiver pronta:

1. Crie a migration SQL em `db/migration/V{n}__descricao.sql`
2. Crie a entidade Java com `@Entity` no módulo correspondente
3. Em `dev`, a migration é aplicada automaticamente ao subir
4. Em `prod`, mude `ddl-auto` para `validate` para garantir consistência

---

## Troubleshooting comum

**Erro: `DATASOURCE_URL` não encontrado**
→ Verifique se `backend/.env` existe e está preenchido. O `spring-dotenv` só lê o `.env` se ele existir na raiz do projeto Spring (onde está o `pom.xml`).

**Erro: SSL connection required**
→ Adicione `?sslmode=require` no final da `DATASOURCE_URL`.

**Erro: Flyway checksum mismatch**
→ Você editou uma migration já aplicada. Nunca edite — crie uma nova `V{n+1}`.

**Erro: HikariPool connection timeout**
→ Neon está em cold start. Aumente `connection-timeout` ou faça um request de "warm-up" na inicialização.

**Erro: `org.hibernate.tool.schema.validate.SchemaValidator` — missing table**
→ A entidade existe mas a migration não foi criada. Crie a migration ou use `ddl-auto: none` em dev temporariamente.
