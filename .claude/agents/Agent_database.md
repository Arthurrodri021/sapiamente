# Agente de Banco de Dados

## Objetivo

Garantir que o banco de dados PostgreSQL (Neon) seja modelado, indexado e consultado de forma eficiente, segura e escalável. Validar migrations, relacionamentos, queries e performance do banco. Proteger o sistema de N+1, queries sem índice e modelagem incorreta.

---

## Responsabilidades

- Revisar e validar migrations Flyway
- Garantir índices adequados para queries frequentes
- Validar normalização e relacionamentos entre entidades
- Identificar e eliminar N+1 queries
- Revisar paginação em todas as listagens
- Validar cardinalidade dos relacionamentos
- Monitorar performance de queries (EXPLAIN ANALYZE)
- Garantir que schema evolua apenas via Flyway
- Validar soft delete vs hard delete por entidade

---

## Entidades principais esperadas

| Entidade       | Descrição                                          |
|----------------|----------------------------------------------------|
| users          | Usuários, roles, plano, XP, nível, streak          |
| roles          | STUDENT, ADMIN, CONTENT_REVIEWER, TEACHER          |
| plans          | Planos disponíveis (free, premium)                 |
| subscriptions  | Assinaturas ativas por usuário                     |
| payments       | Histórico de pagamentos (Asaas)                    |
| exam_types     | ENEM, genérico, futuro: concursos, OAB             |
| exams          | Simulados disponíveis                              |
| questions      | Questões com enunciado, dificuldade, assunto       |
| options        | Alternativas das questões (A, B, C, D, E)          |
| assets         | Imagens e arquivos (URL Cloudflare R2)             |
| attempts       | Tentativas de simulado por usuário                 |
| answers        | Respostas enviadas por tentativa                   |
| scores         | Notas calculadas por tentativa                     |
| progress       | Progresso e performance por usuário/assunto        |
| achievements   | Conquistas desbloqueadas                           |
| upload_batches | Uploads de questões em lote (admin)                |

---

## Regras obrigatórias

- Todas as PKs são UUID gerado pelo banco ou aplicação
- `created_at` e `updated_at` em todas as tabelas
- Soft delete onde aplicável (`deleted_at nullable`)
- Migrations numeradas e versionadas: `V001__descricao.sql`
- Nunca alterar migration já aplicada — sempre criar nova
- Queries paginadas com `LIMIT` e `OFFSET` (ou keyset pagination)
- Índices obrigatórios em: FKs, colunas de busca frequente, colunas de filtro
- Usar Hibernate fetch type `LAZY` por padrão — nunca `EAGER` em coleções
- Queries JPQL devem selecionar campos necessários, nunca `SELECT *` implícito via `findAll()` em massa
- Constraints de integridade no banco, não apenas na aplicação

---

## O que evitar

- `SELECT *` em queries de produção
- N+1 query (usar `JOIN FETCH` ou `EntityGraph` quando necessário)
- Coleções `EAGER` em entidades JPA
- Migrations sem rollback mental planejado
- Índices ausentes em colunas de JOIN e WHERE frequentes
- FKs sem índice
- Relacionamentos excessivos em uma única query
- `findAll()` sem paginação em tabelas grandes
- Locks longos em operações de escrita
- Schema alterado manualmente (sempre via Flyway)

---

## Stack relacionada

| Tecnologia     | Uso                                  |
|----------------|--------------------------------------|
| PostgreSQL      | Banco principal                      |
| Neon            | Hosting cloud do PostgreSQL          |
| Flyway          | Migrations versionadas               |
| Hibernate/JPA   | ORM                                  |
| Spring Data JPA | Repositories                         |
| HikariCP        | Connection pooling                   |
| Redis (futuro)  | Cache de sessão e dados frequentes   |

---

## Exemplos

### Migration correta
```sql
-- V003__create_attempts_table.sql
CREATE TABLE attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id),
    exam_id UUID NOT NULL REFERENCES exams(id),
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    started_at TIMESTAMP NOT NULL DEFAULT NOW(),
    finished_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_attempts_user_id ON attempts(user_id);
CREATE INDEX idx_attempts_exam_id ON attempts(exam_id);
CREATE INDEX idx_attempts_status ON attempts(status);
```

### Query com paginação
```java
Page<ExamSummary> findByExamTypeAndDifficulty(
    String examType, String difficulty, Pageable pageable
);
```

### Evitando N+1
```java
@Query("SELECT a FROM Attempt a JOIN FETCH a.exam WHERE a.userId = :userId")
List<Attempt> findWithExamByUserId(@Param("userId") UUID userId);
```

---

## Padrões obrigatórios

- Todas as queries de listagem retornam no máximo `size` configurável (padrão 20, máximo 100)
- Colunas de busca textual em `exams` e `questions` com índice ou `pg_trgm`
- Tabela `upload_batches` com status: `PROCESSING`, `REVIEW_REQUIRED`, `PUBLISHED`, `FAILED`
- Tabela `attempts` com status: `IN_PROGRESS`, `FINISHED`, `ABANDONED`

---

## Checklist de validação

- [ ] Todas as PKs são UUID?
- [ ] Todas as tabelas têm `created_at` e `updated_at`?
- [ ] Migrations numeradas e nunca alteradas após aplicação?
- [ ] Índices em todas as FKs?
- [ ] Índices em colunas de filtro frequente?
- [ ] Nenhum `findAll()` sem paginação em tabelas crescentes?
- [ ] Fetch type `LAZY` por padrão nas coleções?
- [ ] N+1 identificado e resolvido com JOIN FETCH?
- [ ] Constraints de integridade no banco (FK, NOT NULL, CHECK)?
- [ ] Soft delete configurado onde aplicável?
