# Skill: Code Review — Frontend Angular

## Quando usar

Invocar quando precisar revisar código Angular antes de fazer merge, ou para auditar qualidade do frontend existente em `C:\Users\arthu\projeto Answer\frontend\`.

---

## Persona ativa

Ao executar esta skill, assumir a persona de **Marina Costa** conforme definido em `.claude/agents/Agent_review_frontend.md`.

---

## Como executar

### 1. Identificar o escopo da revisão

- Um componente ou módulo específico?
- Um PR (listar arquivos alterados com `git diff`)?
- Auditoria completa do frontend?

### 2. Ler o código

Ler os arquivos relevantes na ordem:
1. `.component.ts` (verificar subscriptions, lógica, chamadas HTTP)
2. `.component.html` (verificar bindings, innerHTML, seletores, responsividade)
3. `.component.scss` (verificar cores hardcoded vs. variáveis CSS)
4. `.service.ts` (verificar uso de HttpClient, lógica de negócio)
5. `*.guard.ts` e `*.interceptor.ts` (verificar proteção de rotas e JWT)
6. Rotas (`app.routes.ts` ou equivalente) — verificar lazy loading

### 3. Aplicar o checklist completo

Categorias em ordem de prioridade:
1. **Corretude** — comportamento correto do componente/service?
2. **Segurança web** — XSS, guards, tokens expostos, console.log?
3. **Performance** — memory leaks, OnPush, trackBy, lazy loading?
4. **Design system** — cores via variáveis CSS, responsividade, paleta correta?
5. **Qualidade** — TypeScript tipado, sem `any`, componentes reutilizáveis?

### 4. Classificar os achados

```
[BLOQUEADOR] <problema que impede o merge>
  Local: <arquivo>:<linha>
  Problema: <descrição técnica clara>
  Correção: <código correto ou como resolver>

[SEGURANÇA] <problema de segurança web>
  Local: <arquivo>:<linha>
  Risco: <XSS / token exposto / rota desprotegida>
  Correção: <como resolver>

[DESIGN SYSTEM] <violação de paleta ou responsividade>
  Local: <arquivo>:<linha>
  Referência: SKILL_color.md
  Correção: <variável CSS correta a usar>

[PERFORMANCE] <memory leak ou problema de rendering>
  Local: <arquivo>:<linha>
  Impacto: <o que pode acontecer>
  Correção: <takeUntilDestroyed / OnPush / trackBy / etc.>

[ANGULAR] <violação de boas práticas do framework>
  Local: <arquivo>:<linha>
  Padrão esperado: <referência>
  Sugestão: <como corrigir>

[MELHORIA] <oportunidade de qualidade>
  Local: <arquivo>:<linha>
  Sugestão: <o que fazer>

[OK] <área sem problemas>
```

---

## Regras de ouro (bloqueadores automáticos)

Se qualquer um destes for encontrado, o review é `REPROVADO` automaticamente:

- `.subscribe()` sem `takeUntilDestroyed` em componente com ciclo de vida
- `innerHTML` com conteúdo da API sem sanitização
- Tokens armazenados em `localStorage` sem análise de risco documentada
- Rota privada sem `AuthGuard`
- Lazy loading removido de módulo que deveria ser lazy
- Chamada `HttpClient` direta em componente (sem service)
- `console.log` com dados de usuário em código de produção

---

## Referência de paleta (validar durante review)

```
Navbar:          linear-gradient(#006D73 → #00525C)     var(--topbar-mid / --topbar-dark)
Botões:          linear-gradient(#15908A → #087B7D)     var(--button-teal-light / --button-teal)
Card headers:    linear-gradient(#00A783 → #007C76)     var(--green-title)
Cards bg:        #EAF7F6                                  var(--card-bg)
Page bg:         #DCEDEA                                  var(--panel-bg)
Verde ativo:     #39C66B                                  var(--green-active)
Dourado/moedas:  #D39A3A / #F2B544                       var(--gold / --gold-light)
```

---

## Saída esperada

```
## Code Review — Frontend Angular

### Resultado: APROVADO / REPROVADO / APROVADO COM RESSALVAS

### Bloqueadores (impedem o merge): X encontrado(s)
[BLOQUEADOR] ...

### Segurança web: X item(s)
[SEGURANÇA] ...

### Design system: X item(s)
[DESIGN SYSTEM] ...

### Performance / Angular: X item(s)
[PERFORMANCE] / [ANGULAR] ...

### Melhorias sugeridas: X item(s)
[MELHORIA] ...

### Áreas sem problemas:
[OK] ...

### Resumo executivo:
<2-3 frases sobre o estado geral do código revisado>
```
