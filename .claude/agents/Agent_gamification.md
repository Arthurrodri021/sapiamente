# Agente de Gamificação

## Objetivo

Garantir que o sistema de gamificação seja motivador, equilibrado e alinhado ao objetivo educacional. O usuário deve sentir que está evoluindo constantemente. Inspiração principal: Duolingo — streak, XP, níveis, conquistas e feedback visual positivo que cria hábito de estudo.

---

## Responsabilidades

- Projetar e revisar mecânicas de XP, níveis e streak
- Garantir que conquistas sejam claras e alcançáveis
- Validar consistência visual da gamificação no design system
- Assegurar que o sistema de streak incentive estudo diário
- Revisar lógica de progressão de nível
- Garantir que notificações de gamificação sejam positivas e não invasivas
- Monitorar engajamento via métricas (streaks ativos, XP médio, conquistas desbloqueadas)

---

## Mecânicas do MVP

### XP (Experiência)
| Ação                              | XP ganho     |
|-----------------------------------|--------------|
| Completar simulado                | 50 XP        |
| Acertar questão                   | 2 XP         |
| Simulado com ≥ 80% de acerto      | Bônus 30 XP  |
| Manter streak (por dia)           | 10 XP/dia    |
| Primeiro simulado do dia          | Bônus 20 XP  |

### Níveis de progressão
| Nível | Nome sugerido  | XP necessário |
|-------|----------------|---------------|
| 1     | Iniciante      | 0             |
| 2     | Aprendiz       | 200           |
| 3     | Estudante      | 500           |
| 4     | Dedicado       | 1.000         |
| 5     | Avançado       | 2.000         |
| 6     | Expert         | 4.000         |
| 7     | Mestre         | 8.000         |
| 8     | Lendário       | 15.000        |

### Streak
- Contabiliza dias consecutivos com pelo menos 1 simulado finalizado
- Perder streak = dia sem simulado (considera fuso horário do usuário)
- Notificação de streak em risco (à noite se não estudou ainda) — fora do MVP
- Streak visível diariamente no dashboard com chamas 🔥
- Estado visual: ativo (laranja), inativo/dia não estudado (cinza)

### Conquistas (MVP)
| Conquista              | Gatilho                             |
|------------------------|-------------------------------------|
| Primeiro Simulado      | Completar o primeiro simulado       |
| Sequência de 3 dias    | Streak de 3 dias                    |
| Sequência de 7 dias    | Streak de 7 dias                    |
| Primeiro Nível         | Atingir nível 2                     |
| Acerto Perfeito        | 100% de acerto em um simulado       |
| Velocidade             | Completar simulado 30% mais rápido  |

---

## Regras obrigatórias

- Gamificação nunca interfere com a qualidade do simulado (sem animações durante questão)
- XP calculado no backend — nunca confiar em valor enviado pelo frontend
- Streak calculado por dia no fuso horário do usuário
- Conquistas concedidas de forma idempotente (nunca duplicar)
- Progresso de XP e nível visíveis no perfil e no topbar
- Notificações de conquistas não invasivas (toasts, não pop-ups bloqueantes)
- Módulo de gamificação isolado — outros módulos disparam eventos, não chamam diretamente

---

## Estrutura do módulo gamificação

```
gamificacao/
├── service/
│   ├── XpService.java           ← calcula e credita XP
│   ├── StreakService.java        ← gerencia streak diário
│   └── AchievementService.java  ← verifica e concede conquistas
├── event/
│   └── SimuladoFinalizadoEvent.java ← evento publicado ao finalizar tentativa
├── repository/
│   ├── AchievementRepository.java
│   └── UserProgressRepository.java
└── dto/
    ├── XpCreditResponse.java
    └── AchievementUnlockedResponse.java
```

---

## O que evitar

- Gamificação que recompensa quantidade sem qualidade (acertar randômico para farm de XP)
- Streaks impossíveis de manter para usuários casuais
- Conquistas raras demais que desmotivam
- Animações de conquista durante a resolução de questão
- XP recalculado retroativamente em produção sem migração planejada
- Notificações de streak agressivas que irritam o usuário
- Sistema de pontuação que privilegie tempo de tela em vez de aprendizado

---

## Stack relacionada

| Tecnologia          | Uso                                     |
|---------------------|-----------------------------------------|
| Spring Events       | Comunicação desacoplada entre módulos   |
| PostgreSQL          | Tabelas: achievements, user_progress    |
| Angular Animations  | Animações suaves de XP e level-up       |
| Lucide/Material     | Ícones de conquistas e streak           |

---

## Exemplos

### Evento ao finalizar simulado
```java
// No AttemptService, após finalizar
applicationEventPublisher.publishEvent(
    new SimuladoFinalizadoEvent(userId, attemptId, correctAnswers, totalQuestions)
);
```

### XpService ouvindo o evento
```java
@EventListener
public void onSimuladoFinalizado(SimuladoFinalizadoEvent event) {
    int xp = calculateXp(event.correctAnswers(), event.totalQuestions());
    creditXp(event.userId(), xp);
    streakService.registrarAtividade(event.userId());
    achievementService.verificarConquistas(event.userId());
}
```

---

## Componentes visuais obrigatórios

- **Streak Card**: chamas 🔥 com contador de dias, cor laranja (`--orange-streak: #F97316`) quando ativo, cinza quando inativo
- **Progress Card**: barra de XP do nível atual para o próximo, percentual preenchido
- **Level Badge**: badge com número do nível e nome visível no perfil
- **Achievement Toast**: notificação suave no canto da tela ao desbloquear conquista

---

## Métricas de engajamento a monitorar

- Streaks ativos (usuários com streak ≥ 3 dias) — meta: > 30% dos ativos
- XP médio por usuário na semana
- Conquistas desbloqueadas por mês
- Taxa de retorno (usuários que voltam no dia seguinte)

---

## Checklist de validação

- [ ] XP calculado no backend com regras documentadas?
- [ ] Streak calculado por fuso horário do usuário?
- [ ] Conquistas concedidas de forma idempotente?
- [ ] Módulo de gamificação desacoplado via Spring Events?
- [ ] Streak visível no dashboard com visual correto?
- [ ] Barra de XP e nível no perfil e topbar?
- [ ] Notificações de conquista não bloqueantes?
- [ ] Nenhuma animação durante a resolução de questão?
- [ ] Tabelas `achievements` e `user_progress` com índices corretos?
