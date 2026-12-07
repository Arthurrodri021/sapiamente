---
description: A cada commit, incrementa a versão minor (pom.xml e package.json) e atualiza o README.md (versão + data). Ativa sempre que o usuário mencionar que vai commitar ou comitar.
triggers:
  - "vou commitar"
  - "vou comitar"
  - "vou fazer um commit"
  - "antes de commitar"
  - "antes de comitar"
  - "commite"
  - "comite"
---

# Skill: Bump Version + README

## Quando ativar

Sempre que o usuário disser algo como "vou commitar", "vou comitar", "commite", "vou fazer um commit" ou expressão equivalente, execute esta skill **antes de responder qualquer outra coisa**.

> **Importante:** se a versão já tiver sido incrementada nesta mesma sessão para as mudanças que estão para entrar no commit (ou seja, o working tree já contém o bump ainda não commitado), **não incremente de novo** — apenas garanta que o README reflete essa versão. Reincrementar pularia uma versão indevidamente.

## O que faz

1. Lê a versão atual de `backend/pom.xml`
2. Incrementa o número **minor** (`MAJOR.MINOR.PATCH` → `MAJOR.(MINOR+1).PATCH`)
3. Atualiza `backend/pom.xml` e `frontend/package.json` com a nova versão
4. Informa ao usuário qual foi a versão anterior e a nova

## Regra de incremento

```
0.1.0  →  0.2.0
0.2.0  →  0.3.0
0.9.0  →  0.10.0
1.3.2  →  1.4.0   (patch é zerado ao incrementar minor)
```

## Passos de execução

### 1. Ler versão atual do pom.xml

Use o Grep para encontrar a linha `<version>X.Y.Z</version>` no `backend/pom.xml`, ignorando a linha do parent (Spring Boot).

Padrão a buscar: `<version>\d+\.\d+\.\d+</version>` — pegar a **segunda** ocorrência (a primeira é a do Spring Boot parent).

### 2. Calcular nova versão

- Separar em `[major, minor, patch]`
- Incrementar `minor` em 1
- Zerar `patch`
- Montar string: `major.(minor+1).0`

### 3. Atualizar os arquivos

**backend/pom.xml** — substituir:
```xml
<version>VERSAO_ATUAL</version>
```
por:
```xml
<version>VERSAO_NOVA</version>
```
Cuidado para não alterar a versão do `<parent>` (Spring Boot). Use contexto suficiente para diferenciar.

**frontend/package.json** — substituir:
```json
"version": "VERSAO_ATUAL",
```
por:
```json
"version": "VERSAO_NOVA",
```

### 4. Atualizar o README.md (obrigatório em todo commit)

No `README.md` existe, logo abaixo do título, a linha:

```
> **Versão:** X.Y.Z · **Última atualização:** AAAA-MM-DD
```

- Substitua `X.Y.Z` pela **versão nova** (a mesma que entrou no pom.xml/package.json).
- Substitua a data por **hoje** (formato `AAAA-MM-DD`). Use a data atual do contexto da sessão (`currentDate`); nunca invente.
- Se a linha de versão não existir no README, adicione-a logo após o título `# ...`.
- Além da versão/data, se o commit introduz uma mudança relevante de funcionalidade (novo módulo, endpoint, rota), atualize a seção correspondente do README. Mudanças triviais (refactor, fix pequeno) só exigem versão + data.

### 5. Confirmar ao usuário

Responder com uma linha curta antes de continuar o assunto do usuário:

```
Versão atualizada: 0.1.0 → 0.2.0 (pom.xml, package.json e README.md)
```

## Observações

- Não fazer commit automaticamente — só atualizar os arquivos (pom.xml, package.json, README.md)
- Não alterar `MAJOR` nem `PATCH` por conta própria
- Desde 2026-10-02 a série é **1.x.x** (marco 1.0.0): continuar incrementando só o minor (1.0.0 → 1.1.0)
- Se a versão não for encontrada, avisar o usuário e não alterar nada
- A data de "hoje" está no contexto da sessão (campo `currentDate`) — use essa, nunca invente
- Após atualizar, continuar normalmente com o que o usuário pediu
