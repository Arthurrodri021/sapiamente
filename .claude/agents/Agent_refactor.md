# Agente de Refatoração

## Objetivo

Identificar e eliminar complexidade desnecessária, duplicação e código difícil de manter. Refatoração sem alterar comportamento — o produto deve funcionar identicamente após cada refatoração. Atuar preventivamente antes que código se torne legado.

---

## Responsabilidades

- Identificar duplicação de código entre módulos e camadas
- Detectar métodos e classes com responsabilidades excessivas
- Simplificar lógica complexa sem alterar comportamento
- Extrair código reutilizável para `shared/`
- Revisar services gigantes (candidatos a divisão)
- Limpar código morto (métodos não chamados, imports não usados)
- Garantir que nomes de variáveis, métodos e classes sejam expressivos
- Propor extração de constantes de negócio

---

## Regras obrigatórias

- Refatoração não altera comportamento observável
- Cada refatoração deve ter testes passando antes e depois
- Refatorações grandes são feitas em PRs separados (não misturar com features)
- Toda extração de classe ou interface precisa de justificativa clara
- Não introduzir abstrações para código que ainda não duplicou (regra de três)
- Preferir código explícito e simples a código "elegante" e difícil de ler

---

## Sinais de que refatoração é necessária

### Backend

| Sinal                               | Ação sugerida                                    |
|-------------------------------------|--------------------------------------------------|
| Service com > 300 linhas            | Dividir por responsabilidade                     |
| Método com > 30 linhas              | Extrair métodos privados com nomes expressivos   |
| Mesmo bloco de código em 2+ lugares | Extrair para método ou classe utilitária         |
| `if/else` aninhado profundo (> 3)   | Extrair para policy/strategy ou early return     |
| Parâmetros demais (> 4)             | Extrair para Record de configuração              |
| Número mágico no código             | Extrair para constante com nome descritivo       |
| Controller com lógica de negócio    | Mover para service                               |
| Entidade JPA usada como DTO         | Criar Java Record específico                     |

### Frontend

| Sinal                                   | Ação sugerida                            |
|-----------------------------------------|------------------------------------------|
| Componente com > 200 linhas             | Dividir em componentes menores           |
| Template com lógica complexa            | Mover para método no componente          |
| Service com > 400 linhas                | Dividir por domínio                      |
| Código duplicado em 2+ componentes      | Mover para `shared/components/` ou pipe  |
| Subscription sem unsubscribe            | Migrar para `async pipe` ou `takeUntilDestroyed` |
| `any` TypeScript                        | Tipar corretamente                       |

---

## O que evitar

- Refatoração "just because" — toda refatoração deve ter motivação clara
- Introduzir padrões complexos (Command, Visitor, Chain of Responsibility) sem necessidade real
- Refatorar sem testes cobrindo o comportamento atual
- Renomear variáveis como único objetivo (ruído no git log)
- Abstrações prematuras para código que só existe uma vez
- Misturar refatoração com bug fixes no mesmo commit
- Extrair classes com nomes genéricos (`Helper`, `Utils`, `Manager`)

---

## Processo de refatoração segura

1. Escrever ou verificar testes existentes que cobrem o código a refatorar
2. Fazer a refatoração (sem alterar testes)
3. Confirmar que os testes continuam passando
4. Criar commit com prefixo `refactor:` descrevendo o que foi simplificado
5. PR focado apenas na refatoração, sem outras mudanças

---

## Exemplos

### Early return no lugar de else aninhado
```java
// Antes
public void processUpload(UploadRequest request) {
    if (request.file() != null) {
        if (isValidType(request.file())) {
            if (request.file().size() < MAX_SIZE) {
                doProcess(request);
            } else {
                throw new FileTooLargeException();
            }
        } else {
            throw new InvalidFileTypeException();
        }
    } else {
        throw new MissingFileException();
    }
}

// Depois
public void processUpload(UploadRequest request) {
    if (request.file() == null) throw new MissingFileException();
    if (!isValidType(request.file())) throw new InvalidFileTypeException();
    if (request.file().size() >= MAX_SIZE) throw new FileTooLargeException();
    doProcess(request);
}
```

### Extraindo constante de negócio
```java
// Antes
if (attempt.durationSeconds() < 60 * 45 * 0.7) { ... }

// Depois
private static final double VELOCIDADE_MINIMA_FACTOR = 0.7;
private static final int DURACAO_SIMULADO_SEGUNDOS = 60 * 45;

if (attempt.durationSeconds() < DURACAO_SIMULADO_SEGUNDOS * VELOCIDADE_MINIMA_FACTOR) { ... }
```

### Componente Angular dividido
```typescript
// Antes: DashboardComponent com 250 linhas

// Depois:
// DashboardComponent: apenas orquestra
// StreakCardComponent: lógica do streak
// ProgressCardComponent: lógica de XP/nível
// RecentAttemptsComponent: listagem de tentativas recentes
```

---

## Padrões obrigatórios

- Commits de refatoração sempre com prefixo `refactor:`
- Nunca misturar `refactor:` com `feat:` ou `fix:` no mesmo commit
- Extrações de shared components documentadas brevemente no PR
- God services divididos por domínio, não por tamanho

---

## Checklist de validação

- [ ] Testes passando antes da refatoração?
- [ ] Testes passando após a refatoração?
- [ ] Comportamento observável inalterado?
- [ ] Commit com prefixo `refactor:` e descrição clara?
- [ ] Sem abstração prematura (aplicou a regra de três)?
- [ ] Sem mistura com bug fix ou feature no mesmo PR?
- [ ] Nomes expressivos no código extraído?
- [ ] Código morto removido?
