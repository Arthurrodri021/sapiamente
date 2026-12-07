# Regras de Correção

## Objetivo

Permitir múltiplas estratégias de correção conforme o tipo de prova.

O sistema deve começar com ENEM, mas não pode ficar preso a ele.

## Estratégia técnica

Criar uma abstração de correção:

```text
ScoreStrategy
  - calculate(attempt)
```

Implementações sugeridas:

```text
SimpleScoreStrategy
WeightedScoreStrategy
EnemApproximationStrategy
CustomExamScoreStrategy
```

Cada tipo de prova pode escolher sua estratégia.

## Correção simples

Uso:
- simulados genéricos;
- provas escolares;
- primeiras versões do MVP;
- mocks iniciais.

Regra:

```text
nota = acertos / total_de_questoes * 100
```

Métricas:
- total de questões;
- acertos;
- erros;
- percentual;
- tempo total;
- tempo médio por questão;
- desempenho por disciplina.

## Correção ponderada

Uso:
- vestibulares com pesos;
- provas personalizadas;
- áreas com importância diferente.

Exemplo:

```text
nota = soma(peso_da_questao_acertada) / soma(pesos_totais) * 100
```

## Correção ENEM

O ENEM usa TRI, Teoria de Resposta ao Item.

Isso significa que a nota oficial não é calculada apenas pelo número de acertos. A nota considera a consistência pedagógica das respostas e os parâmetros estatísticos das questões.

Parâmetros clássicos da TRI:
- discriminação;
- dificuldade;
- acerto casual.

## Limitação importante

Para calcular uma nota ENEM realmente fiel, seria necessário ter os parâmetros estatísticos calibrados de cada item.

Sem esses parâmetros, o sistema deve apresentar:
- percentual de acerto;
- desempenho por área;
- coerência de acertos por dificuldade;
- estimativa estilo ENEM;
- aviso de que a nota é estimada, não oficial.

Texto recomendado:

```text
Esta é uma estimativa baseada no seu padrão de acertos. A nota oficial do ENEM usa TRI com parâmetros estatísticos próprios do INEP.
```

## MVP ENEM aproximado

Para a primeira versão:

1. Classificar questões por dificuldade:
   - fácil;
   - média;
   - difícil.

2. Calcular:
   - acertos fáceis;
   - acertos médios;
   - acertos difíceis;
   - erros fáceis;
   - erros médios;
   - erros difíceis.

3. Gerar indicadores:
   - percentual geral;
   - coerência;
   - domínio por área;
   - estimativa de faixa.

## Coerência pedagógica simples

Ideia:
- acertar muitas difíceis e errar muitas fáceis indica baixa coerência;
- acertar fáceis e médias antes das difíceis indica maior coerência.

Exemplo de cálculo inicial:

```text
coerencia = 
  (acertos_faceis * 1.0) +
  (acertos_medios * 1.2) +
  (acertos_dificeis * 1.5) -
  (erros_faceis * 1.4)
```

Esse cálculo não é TRI oficial. Serve apenas como indicador interno.

## Áreas do ENEM

Áreas iniciais:
- Linguagens, Códigos e suas Tecnologias;
- Ciências Humanas e suas Tecnologias;
- Ciências da Natureza e suas Tecnologias;
- Matemática e suas Tecnologias;
- Redação, se entrar no futuro.

## Redação

Não entra no primeiro MVP.

Futuro:
- correção manual;
- rubricas por competência;
- IA como apoio;
- revisão humana obrigatória se houver nota sensível.

## Saída esperada da API

Exemplo:

```json
{
  "attemptId": "uuid",
  "examType": "ENEM",
  "totalQuestions": 45,
  "correctAnswers": 31,
  "wrongAnswers": 14,
  "percentage": 68.89,
  "estimatedScoreRange": {
    "min": 610,
    "max": 690
  },
  "coherence": "MEDIUM",
  "officialScore": false,
  "areas": [
    {
      "name": "Matemática e suas Tecnologias",
      "correctAnswers": 31,
      "totalQuestions": 45,
      "percentage": 68.89
    }
  ]
}
```

