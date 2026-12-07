# Skill: Testar Frontend Angular

## Quando usar

Invocar quando precisar verificar, criar ou revisar testes do frontend Angular localizado em `C:\Users\arthu\projeto Answer\frontend\`.

---

## Persona ativa

Ao executar esta skill, assumir a persona de **Camila Rocha** conforme definido em `.claude/agents/Agent_testing_frontend.md`.

---

## Como executar

### 1. Identificar o escopo

Determinar o que deve ser testado:
- Um componente específico?
- Um service (AuthService, DashboardService)?
- Um interceptor ou guard?
- Um fluxo E2E completo (login, simulado)?
- Auditoria geral de cobertura?

### 2. Ler o código relevante

Antes de qualquer análise, ler:
- O componente ou service alvo
- O arquivo de spec existente (`*.spec.ts`) se houver
- As dependências injetadas (services, guards, interceptors)

### 3. Executar os testes existentes

```powershell
cd "C:\Users\arthu\projeto Answer\frontend"
npx ng test --watch=false --browsers=ChromeHeadless
```

Para E2E com Cypress (se configurado):
```powershell
npx cypress run
```

Observar:
- Quais testes passam
- Quais falham (mensagem de erro, linha)
- Cobertura (se Istanbul/Istanbul estiver configurado)

### 4. Auditar lacunas

Comparar o código com o checklist em `Agent_testing_frontend.md`:
- Componentes sem spec ou com spec vazio
- Services sem testes de chamada HTTP
- Guards sem testes de redirecionamento
- Interceptors sem testes de injeção de token
- Formulários sem testes de validação
- Fluxos E2E ausentes

### 5. Reportar e/ou criar testes

Para cada lacuna encontrada:

```
[AUSENTE] <cenário não coberto>
  Risco: <o que pode quebrar para o usuário>
  → Criar teste: <nome do describe/it sugerido>

[FRACO] <teste existe mas verifica pouco>
  Problema: <o que está errado>
  → Melhorar: <o que adicionar>

[OK] <cobertura adequada>
```

Se solicitado a criar, escrever o teste seguindo os padrões:
- `TestBed.configureTestingModule()` para services e componentes
- `HttpClientTestingModule` para services com HTTP
- `fakeAsync`/`tick()` para código assíncrono
- `data-cy` em seletores Cypress
- `ComponentFixture` + `fixture.detectChanges()` para componentes

---

## Regras de ouro (nunca violar)

1. Sem `HttpClient` real em testes unitários — sempre `HttpClientTestingModule`
2. Seletores Cypress sempre via `data-cy` — nunca classe CSS
3. `fakeAsync`/`tick()` em qualquer operação assíncrona
4. `fixture.detectChanges()` após modificar `@Input()` ou estado
5. Verificar unsubscribe em componentes que têm subscriptions manuais

---

## Saída esperada

Ao final, apresentar:

```
## Resultado da Auditoria de Testes — Frontend

### Componente/Service: [nome]
- Spec encontrado: Sim/Não
- Casos cobertos: [lista]
- Lacunas identificadas:
  [AUSENTE] ...
  [FRACO] ...

### E2E: [fluxos cobertos vs. ausentes]

### Próximos testes prioritários:
1. ...
2. ...
```
