---
description: Gera arquivo .md de cobertura total de testes unitários para uma funcionalidade nova ou modificada. Analisa o código, mapeia todos os cenários (happy path, edge cases, segurança, erros) e salva em docs/tests/. Use quando uma feature nova for concluída ou quando precisar de um plano de testes detalhado para um módulo.
---

# Skill: Unit Test Coverage — Gerador de Plano de Testes

## O que faz

Analisa o código de uma funcionalidade (nova ou modificada) e gera um arquivo `.md` completo com:

- Todos os cenários de teste unitário mapeados
- Happy path, edge cases, erros esperados e cenários de segurança
- Pronto para ser executado por um agente de testes (backend ou frontend)

O arquivo gerado é salvo em `docs/tests/<modulo>-test-plan.md`.

---

## Como invocar

```
/unit-test-coverage [alvo]
```

Exemplos de alvo:
- `roleta` — módulo completo (backend + frontend)
- `backend/roleta` — somente backend
- `frontend/roleta` — somente frontend
- `AttemptService` — classe específica
- `new` — tudo que mudou no git (diff vs main)
- (sem argumento) — detecta automaticamente pelo git diff

---

## Passo a passo de execução

### 1. Identificar o escopo

Se o alvo foi passado como argumento, usar diretamente.

Se não foi passado, detectar automaticamente:

```powershell
git diff main --name-only
```

Filtrar apenas arquivos `.java` e `.ts` relevantes (ignorar migrations, configs, DTOs sem lógica).

---

### 2. Ler o código alvo

**Para backend (Java/Spring Boot):**
- Ler o `*Service.java` principal do módulo
- Ler o `*Controller.java` correspondente
- Ler os repositórios (`*Repository.java`)
- Ler os DTOs/Records usados
- Verificar se existe `*Test.java` ou `*Tests.java` em `src/test/`

**Para frontend (Angular):**
- Ler o `*.component.ts` principal
- Ler o `*.service.ts` correspondente
- Ler o `*.model.ts` ou interfaces usadas
- Verificar se existe `*.spec.ts`

---

### 3. Mapear todos os cenários

Para cada método público / endpoint / função do componente, mapear:

#### Categoria A — Happy Path
- Entrada válida mínima
- Entrada válida completa
- Variações esperadas de input correto

#### Categoria B — Edge Cases
- Campo vazio / null / undefined
- Strings com apenas espaços
- Números no limite (0, negativos, máximo)
- Listas vazias
- Primeiro uso (sem histórico)
- Uso repetido (idempotência)
- Concorrência (dois requests simultâneos, se aplicável)

#### Categoria C — Erros de Entrada
- Campos obrigatórios ausentes → 400
- Formato inválido → 400
- Tamanho excedido → 400
- Enum inválido → 400

#### Categoria D — Segurança e Autorização
- Sem token → 401
- Token expirado → 401
- Token de outro usuário em recurso próprio → 403
- Role insuficiente (STUDENT tentando rota ADMIN) → 403
- Ownership: Usuário B tentando acessar recurso do Usuário A → 403
- SQL/command injection no input
- XSS no input textual

#### Categoria E — Regras de Negócio
- Estado inválido (ex: tentar finalizar uma sessão já finalizada)
- Limite de plano atingido (FREE tentando recurso PREMIUM)
- Streak atualizado corretamente ao concluir
- XP creditado com valor correto por dificuldade
- Streak não quebrado em uso consecutivo

#### Categoria F — Integração com Banco
- Persistência correta (salvar e buscar retorna o mesmo dado)
- Rollback em falha parcial
- Ausência de N+1 query em listagens

---

### 4. Estrutura do arquivo gerado

Criar o arquivo em `docs/tests/<modulo>-test-plan.md` com este formato:

```markdown
# Plano de Testes — [NomeDoMódulo]

**Gerado em:** [data]
**Alvo:** [arquivo(s) analisado(s)]
**Tipo:** Backend / Frontend / Full-Stack

---

## Resumo de Cobertura

| Categoria          | Cenários mapeados | Status |
|--------------------|-------------------|--------|
| Happy Path         | X                 | ⏳ pendente |
| Edge Cases         | X                 | ⏳ pendente |
| Erros de Entrada   | X                 | ⏳ pendente |
| Segurança          | X                 | ⏳ pendente |
| Regras de Negócio  | X                 | ⏳ pendente |
| Integração/Banco   | X                 | ⏳ pendente |
| **TOTAL**          | **X**             |        |

---

## Cenários por Método/Endpoint

### [NomeDoMétodoOuEndpoint]

**Arquivo:** `caminho/relativo/Arquivo.java`
**Assinatura:** `ReturnType methodName(Params)`

#### Happy Path

- [ ] `deve_[resultado]_quando_[condicao]`
  - **Arrange:** [o que preparar]
  - **Act:** [o que chamar]
  - **Assert:** [o que verificar]

#### Edge Cases

- [ ] `deve_[resultado]_quando_[condicao_limite]`
  - **Arrange:** ...
  - **Act:** ...
  - **Assert:** ...

#### Erros Esperados

- [ ] `deve_retornar_400_quando_[campo_invalido]`
- [ ] `deve_lancar_[ExceptionType]_quando_[condicao]`

#### Segurança

- [ ] `deve_retornar_401_quando_sem_token`
- [ ] `deve_retornar_403_quando_outro_usuario_tenta_acessar`

#### Regras de Negócio

- [ ] `deve_[regra_especifica]_quando_[condicao_de_negocio]`

---

## Mocks necessários

Lista de dependências que devem ser mockadas:

- `[InterfaceOuClasse]` — motivo do mock
- ...

---

## Notas para o agente de testes

- Padrão obrigatório: `@ExtendWith(MockitoExtension.class)` para unitários Java
- Banco real via Testcontainers em testes de integração — nunca H2 ou mock de JPA
- Ownership sempre testado: usuário B deve receber 403 ao acessar recurso do usuário A
- Angular: `HttpClientTestingModule` obrigatório — nunca `HttpClient` real
- Cada cenário `[ ]` deve virar exatamente um método `@Test` / `it()`
```

---

### 5. Registrar o arquivo gerado

Após salvar o arquivo, registrar no `docs/tests/INDEX.md` (criar se não existir):

```markdown
| Módulo | Arquivo | Total de Cenários | Data |
|--------|---------|-------------------|------|
| [modulo] | [modulo]-test-plan.md | X | [data] |
```

---

## Regras de qualidade do plano gerado

1. **Cada cenário deve ser auto-explicativo** — o nome do teste já deve descrever Arrange/Act/Assert de forma resumida
2. **Sem cenários vagos** como "deve funcionar corretamente" — sempre específico
3. **Ownership obrigatório** em todo endpoint que recebe `userId` ou acessa recurso por ID
4. **Contagem real** — o resumo de cobertura deve refletir exatamente os cenários listados
5. **Sem duplicatas** — se o mesmo cenário cobre dois métodos, listar no mais específico
6. **Agrupamento por método** — nunca misturar cenários de métodos diferentes no mesmo bloco

---

## Saída final (relatório no terminal)

Ao concluir, imprimir:

```
## Plano de Testes Gerado

Arquivo: docs/tests/[modulo]-test-plan.md
Módulo: [nome]
Cenários mapeados: X

Distribuição:
  Happy Path:        X
  Edge Cases:        X
  Erros de Entrada:  X
  Segurança:         X
  Regras de Negócio: X
  Integração/Banco:  X

Próximo passo: executar /unit-test-backend [modulo] ou /unit-test-frontend [modulo] para implementar os testes.
```
