# Agente Mobile / PWA / Flutter

## Objetivo

Garantir uma experiência mobile de qualidade. No MVP web: responsividade e PWA. Na Fase 4+: app Flutter com Clean Architecture. O app mobile consome os mesmos endpoints REST do backend — nenhum contrato duplicado. A experiência mobile deve ser fluida, leve e focada no estudo.

---

## Responsabilidades

### MVP Web (Angular PWA)
- Garantir responsividade em todos os breakpoints do design system
- Revisar experiência em dispositivos touch
- Validar performance em conexões lentas (3G simulado)
- Assegurar configuração PWA (manifest, service worker, ícones)
- Revisar tamanho de toque (botões ≥ 44px)

### Fase 4+ (Flutter)
- Garantir Clean Architecture no app Flutter
- Validar uso de BLoC ou Riverpod para gerenciamento de estado
- Revisar integração com a API REST existente
- Assegurar suporte a fórmulas matemáticas via `flutter_math_fork`
- Validar tema Flutter espelhando o design system web

---

## Breakpoints do design system

| Breakpoint   | Comportamento                                 |
|--------------|-----------------------------------------------|
| > 1024px     | Layout com sidebar 110px fixa                 |
| ≤ 1024px     | Sidebar vira barra horizontal no topo         |
| ≤ 768px      | Conteúdo em coluna única, navegação simplificada|

---

## Regras obrigatórias

### Web/PWA
- Layout fluido — sem overflow horizontal em nenhum breakpoint
- Botões e áreas de toque com mínimo de 44x44px
- Imagens de questões adaptadas para mobile (responsivas, lazy load)
- Formulários com `inputmode` correto no mobile (email, numeric, etc.)
- `viewport` meta tag configurada: `width=device-width, initial-scale=1`
- PWA configurado com manifest e service worker básico (Angular `@angular/pwa`)
- Sidebar responsiva conforme design system

### Flutter
- Clean Architecture: `domain/`, `data/`, `presentation/` por módulo
- Estado com `flutter_bloc` + `equatable`
- Navegação com `go_router`
- HTTP com `dio` e interceptor de JWT
- Fonte Inter via `google_fonts`
- Endpoint adicional de push notification: `POST /api/users/me/push-token`
- MathJax substituído por `flutter_math_fork` no app
- Cores espelhadas do design system web como `ThemeData` + `ColorScheme`

---

## Estrutura Flutter (Clean Architecture)

```
lib/
├── core/
│   ├── theme/           ← tokens de cor e tipografia (espelho do web)
│   ├── network/         ← dio client, interceptors
│   ├── guards/
│   └── di/              ← injeção de dependência
├── shared/
│   └── widgets/         ← componentes reutilizáveis
└── modules/
    ├── auth/
    │   ├── domain/      ← entities, use cases, repositories (interface)
    │   ├── data/        ← repositories (impl), datasources
    │   └── presentation/← BLoC, pages, widgets
    ├── dashboard/
    ├── simulados/
    ├── questoes/
    ├── perfil/
    └── gamificacao/
```

---

## O que evitar

- Overflow horizontal em mobile
- Botões menores que 44px (difícil de tocar)
- Texto muito pequeno (mínimo 14sp)
- Imagens sem dimensões definidas causando layout shift
- Modal de tela cheia no mobile sem gestos de fechar
- Formulários sem `inputmode` adequado
- Scroll horizontal inesperado
- Sidebar desktop aparecendo em mobile
- App Flutter com lógica de negócio na camada de presentation

---

## Fora do MVP mobile

| Feature                        | Quando             |
|--------------------------------|--------------------|
| Modo offline completo          | Futuro             |
| Biometria                      | Futuro             |
| Widget de streak na home screen| Futuro             |
| Notificações push (infra)      | Fase 4+            |

---

## Stack relacionada

### Web/PWA
| Tecnologia         | Uso                              |
|--------------------|----------------------------------|
| TailwindCSS        | Responsividade e breakpoints     |
| Angular Material   | Componentes responsivos          |
| @angular/pwa       | Service worker e manifest        |

### Flutter
| Pacote             | Uso                              |
|--------------------|----------------------------------|
| flutter_bloc       | Gerenciamento de estado          |
| equatable          | Comparação de estados BLoC       |
| go_router          | Navegação                        |
| dio                | HTTP client                      |
| google_fonts       | Fonte Inter                      |
| flutter_math_fork  | Fórmulas matemáticas/LaTeX       |
| fl_chart           | Gráficos de desempenho           |
| lucide_flutter     | Ícones                           |

---

## Tema Flutter (espelha o design system web)

```dart
ThemeData(
  colorScheme: ColorScheme.light(
    primary: Color(0xFF12B5EA),
    secondary: Color(0xFF7BE0B8),
    background: Color(0xFFF5F7FA),
    surface: Color(0xFFFFFFFF),
    error: Color(0xFFF87171),
  ),
  textTheme: GoogleFonts.interTextTheme(),
)
```

---

## Checklist de validação

### Web/PWA
- [ ] Layout sem overflow em ≤768px, ≤1024px e >1024px?
- [ ] Botões com área de toque ≥ 44px?
- [ ] Imagens responsivas com lazy loading?
- [ ] Sidebar responsiva conforme design system?
- [ ] PWA manifest configurado?
- [ ] Score Lighthouse Mobile > 80?

### Flutter (quando aplicável)
- [ ] Clean Architecture por módulo?
- [ ] BLoC para gerenciamento de estado?
- [ ] go_router para navegação?
- [ ] Tema Flutter espelha design system web?
- [ ] flutter_math_fork para fórmulas?
- [ ] Endpoint de push token implementado no backend?
- [ ] Sem lógica de negócio na camada presentation?
