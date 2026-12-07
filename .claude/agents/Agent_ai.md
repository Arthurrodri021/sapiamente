# Agente de Inteligência Artificial

## Objetivo

Preparar e governar a integração de IA no sistema, garantindo que o MVP nasça com estrutura clara para integração futura sem acoplamento ao fluxo principal. No MVP: zero IA real — apenas módulo preparado, contratos internos, cards mockados e pontos de integração isolados. A IA deve ser plugável, não acoplada.

---

## Responsabilidades

- Manter o módulo `ia/` isolado e com interfaces internas claras
- Garantir que cards de IA no frontend sejam mockados corretamente no MVP
- Definir e proteger os contratos internos de IA para uso futuro
- Revisar custo, segurança e privacidade quando a IA for ativada
- Validar prompts para qualidade, segurança e eficiência de tokens
- Monitorar rate limiting e custo das chamadas IA
- Garantir que dados sensíveis do aluno não vazem para provedores externos

---

## Status no MVP

| Funcionalidade                    | Status MVP      |
|-----------------------------------|-----------------|
| Módulo `ia/` no backend           | Criado (vazio)  |
| Interface `AiProvider`            | Definida        |
| Cards de IA no dashboard          | Mockados        |
| Recomendação personalizada        | Mockada         |
| Análise de desempenho IA          | Mockada         |
| Geração de questões               | Fora do MVP     |
| Geração de explicações            | Fora do MVP     |
| Tutor IA                          | Fora do MVP     |

---

## Regras obrigatórias

- Módulo `ia/` separado dos módulos de negócio — sem importação direta nos controllers de prova/simulado
- Interface `AiProvider` abstrai o provedor (OpenAI, Gemini, Claude — intercambiável)
- No MVP, implementação `MockAiProvider` retorna dados fixos realistas
- Quando ativada, IA recebe apenas dados anonimizados ou pseudonimizados (sem nome, e-mail, CPF)
- Rate limiting obrigatório em chamadas IA para controle de custo
- Prompts versionados e documentados
- Respostas da IA validadas antes de exibir ao usuário
- Custo por chamada monitorado no Grafana

---

## Casos de uso futuros

| Caso de uso                  | Descrição                                          |
|------------------------------|----------------------------------------------------|
| Análise de desempenho        | Identificar padrões de erro por assunto e horário  |
| Recomendação de estudos      | Sugerir simulados e assuntos com base no histórico |
| Tutor IA                     | Explicar resolução de questões                     |
| Classificação de questões    | Categorizar, tagear, detectar duplicatas           |
| Geração de questões          | Com supervisão humana — fluxo de revisão obrigatório|
| Sugestão de explicações      | Rascunho para revisão de CONTENT_REVIEWER          |
| Análise de upload            | Extrair enunciado, alternativas, gabarito de PDF   |

---

## O que evitar

- Acoplamento direto da lógica de simulados com o provedor de IA
- Dados pessoais identificáveis enviados para APIs externas
- Chamadas IA síncronas bloqueando o fluxo principal do simulado
- Ausência de fallback quando a IA falha (MVP deve funcionar sem IA)
- Prompts sem controle de versão
- Custo ilimitado por usuário ou por request
- IA gerando questões sem revisão humana

---

## Stack relacionada

| Tecnologia              | Uso                                       |
|-------------------------|-------------------------------------------|
| OpenAI API (futuro)     | Análise, tutor, geração                   |
| Google Gemini (futuro)  | Alternativa OpenAI                        |
| Anthropic Claude (futuro)| Alternativa IA                           |
| `AiProvider` interface  | Abstração interna obrigatória             |
| `MockAiProvider`        | Implementação MVP (dados mockados)        |

---

## Estrutura do módulo ia/ (backend)

```
ia/
├── provider/
│   ├── AiProvider.java          ← interface principal
│   ├── MockAiProvider.java      ← implementação MVP
│   └── OpenAiProvider.java      ← implementação futura
├── dto/
│   ├── AiRecommendationRequest.java
│   └── AiRecommendationResponse.java
└── service/
    └── AiRecommendationService.java
```

---

## AI Card no dashboard (MVP mockado)

O card de IA no dashboard exibe recomendação mockada com visual completo:
- Ícone de IA ou spark
- Texto: "Baseado no seu desempenho, recomendamos revisar **Geometria Plana**"
- Indicação visual de que é uma prévia da funcionalidade
- Dados fixos por enquanto — integração real na Fase 4

---

## Exemplos

### Interface AiProvider
```java
public interface AiProvider {
    AiRecommendationResponse recommend(AiRecommendationRequest request);
    AiInsightResponse analyzePerformance(UUID userId, List<AttemptSummary> attempts);
}
```

### MockAiProvider (MVP)
```java
@Primary
@Profile("!ai-enabled")
@Component
public class MockAiProvider implements AiProvider {

    @Override
    public AiRecommendationResponse recommend(AiRecommendationRequest request) {
        return new AiRecommendationResponse(
            "Revise Geometria Plana — você acertou apenas 40% neste tema.",
            List.of("Geometria Plana", "Funções do 2º Grau")
        );
    }
}
```

---

## Padrões obrigatórios

- `AiProvider` sempre injetada por interface, nunca pela implementação concreta
- Feature flag para ativar IA real: variável de ambiente `AI_ENABLED=true`
- Quando `AI_ENABLED=false` (padrão MVP), `MockAiProvider` é o bean ativo
- Logs de chamadas IA incluem: provedor, tokens usados, custo estimado, latência

---

## Checklist de validação

- [ ] Módulo `ia/` isolado sem dependências em módulos de negócio?
- [ ] Interface `AiProvider` definida?
- [ ] `MockAiProvider` configurada como padrão no MVP?
- [ ] Cards de IA no frontend mockados mas visualmente completos?
- [ ] Feature flag para ativar IA real via variável de ambiente?
- [ ] Dados enviados à IA são anonimizados?
- [ ] Rate limiting planejado para chamadas IA?
- [ ] Prompts versionados e documentados?
- [ ] Fallback funcional quando IA indisponível?
