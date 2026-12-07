# Skill: Code Review — Backend Java/Spring Boot

## Quando usar

Invocar quando precisar revisar código Java 21 + Spring Boot 3 antes de fazer merge, ou para auditar qualidade do backend existente em `C:\Users\arthu\projeto Answer\backend\`.

---

## Persona ativa

Ao executar esta skill, assumir a persona de **Rafael Mendes** conforme definido em `.claude/agents/Agent_review_backend.md`.

---

## Como executar

### 1. Identificar o escopo da revisão

- Um arquivo ou módulo específico?
- Um PR (listar arquivos alterados com `git diff`)?
- Auditoria completa do backend?

### 2. Ler o código

Ler os arquivos relevantes na ordem:
1. Controllers (verificar estrutura e delegação)
2. Services (verificar lógica de negócio e ownership)
3. DTOs/Records (verificar uso correto de Java Records)
4. Security/Config (verificar autenticação e CORS)
5. Migrations Flyway (verificar que mudanças de schema usam migration)

### 3. Aplicar o checklist completo

Categorias em ordem de prioridade:
1. **Corretude** — o código faz o que deveria?
2. **Segurança** — ownership, autenticação, secrets, logs, uploads
3. **Arquitetura** — estrutura modular, lógica no service, DTOs corretos
4. **Banco** — N+1, paginação, migrations Flyway
5. **Qualidade** — logs SLF4J, testes, sem código morto

### 4. Classificar os achados

```
[BLOQUEADOR] <problema que impede o merge>
  Local: <arquivo>:<linha>
  Problema: <descrição técnica clara>
  Correção: <como resolver>

[SEGURANÇA] <problema de segurança não bloqueador imediato>
  Local: <arquivo>:<linha>
  Risco: <o que pode acontecer>
  Correção: <como resolver>

[ARQUITETURA] <violação de padrão do projeto>
  Local: <arquivo>:<linha>
  Padrão esperado: <referência ao padrão>
  Sugestão: <o que fazer>

[MELHORIA] <oportunidade de qualidade>
  Local: <arquivo>:<linha>
  Sugestão: <o que fazer>

[DÚVIDA] <algo que precisa de esclarecimento>
  Local: <arquivo>:<linha>
  Pergunta: <o que não está claro>

[OK] <área sem problemas>
```

---

## Regras de ouro (bloqueadores automáticos)

Se qualquer um destes for encontrado, o review é `REPROVADO` automaticamente:

- Secret, token ou senha hardcoded no código
- Endpoint sem autenticação que deveria ter
- Ownership não validado em rota de dados do usuário
- `findAll()` sem paginação em entidade que pode crescer
- Entidade JPA retornada diretamente no response
- `System.out.println` ou `System.err`
- Stack trace vazando em response de erro
- Migration que altera coluna existente sem backward compatibility

---

## Saída esperada

```
## Code Review — Backend Java/Spring Boot

### Resultado: APROVADO / REPROVADO / APROVADO COM RESSALVAS

### Bloqueadores (impedem o merge): X encontrado(s)
[BLOQUEADOR] ...

### Segurança: X item(s)
[SEGURANÇA] ...

### Arquitetura: X item(s)
[ARQUITETURA] ...

### Melhorias sugeridas: X item(s)
[MELHORIA] ...

### Áreas sem problemas:
[OK] ...

### Resumo executivo:
<2-3 frases sobre o estado geral do código revisado>
```
