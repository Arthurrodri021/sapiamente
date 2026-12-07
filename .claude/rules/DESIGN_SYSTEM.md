# Design System

## Referência visual

O visual é baseado nos documentos `Documentacao DashBoard Angular (Precisa de ajustes).txt` e `Arquitetura + Objetivo.txt`.

Quando imagens de mockup forem adicionadas à pasta `Images/`, elas devem ser usadas como referência complementar para validar o que está descrito aqui.

Inspirações: Duolingo + Notion + Linear + SaaS educacional moderno.

Objetivo visual: fazer o usuário sentir que está evoluindo constantemente.

---

## Paleta de cores

```css
:root {
  --primary:        #12B5EA;
  --primary-dark:   #0D9AC7;
  --secondary:      #7BE0B8;
  --background:     #F5F7FA;
  --surface:        #FFFFFF;
  --border:         #E7ECF2;
  --text-primary:   #1B1F24;
  --text-secondary: #6B7280;
  --success:        #4ADE80;
  --warning:        #FACC15;
  --danger:         #F87171;
  --purple:         #8B5CF6;
  --orange-streak:  #F97316;
}
```

No Flutter, os mesmos tokens devem ser espelhados como `ThemeData` e `ColorScheme`.

---

## Tipografia

Fonte principal: **Inter** (Google Fonts).

Web:
```html
<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700;800&display=swap" rel="stylesheet" />
```

Flutter:
```yaml
# pubspec.yaml
google_fonts: ^6.x
```
```dart
GoogleFonts.inter()
```

---

## Regras visuais

- Bordas arredondadas (border-radius padrão: 16–28px, pill: 999px)
- Sombras suaves: `0 10px 30px rgba(15,23,42,0.05)`
- Espaçamento generoso
- Muito branco visual — fundo claro, cards brancos
- Contraste leve entre elementos
- Animações suaves (transitions 0.3s ease)
- Foco total em leitura durante o simulado

---

## Layout web (Angular)

```
┌──────────────────────────────────────────┐
│ Sidebar (110px fixo)  │  Conteúdo        │
│                       │                  │
│  [Logo]               │  [Topbar]        │
│  Home                 │  [Cards]         │
│  Provas               │  [Streak]        │
│  Ranking              │  [IA mockada]    │
│  Perfil               │                  │
└──────────────────────────────────────────┘
```

Mobile (≤1024px): sidebar vira barra horizontal no topo.
Mobile (≤768px): conteúdo em coluna única.

---

## Estrutura Angular

```
src/app/
├── core/
├── shared/
├── layout/
│   ├── sidebar/
│   └── topbar/
└── modules/
    ├── auth/
    ├── dashboard/
    ├── simulados/
    ├── questoes/
    ├── ranking/
    ├── perfil/
    ├── gamificacao/
    └── configuracoes/
```

---

## Estrutura Flutter (espelha o Angular)

```
lib/
├── core/
│   ├── theme/        ← tokens de cor e tipografia
│   ├── guards/
│   └── services/
├── shared/
│   └── widgets/
└── modules/
    ├── auth/
    ├── dashboard/
    ├── simulados/
    ├── questoes/
    ├── perfil/
    └── gamificacao/
```

---

## Bibliotecas web

| Categoria  | Biblioteca                        |
|------------|-----------------------------------|
| UI         | Angular Material + TailwindCSS    |
| Ícones     | Lucide Angular ou Material Icons  |
| Gráficos   | ApexCharts (ngx-apexcharts)       |
| Animações  | Angular Animations                |
| Fórmulas   | MathJax 3                         |

---

## Bibliotecas Flutter

| Categoria  | Pacote                      |
|------------|-----------------------------|
| UI         | Flutter nativo + Material 3 |
| Fonte      | google_fonts                |
| Ícones     | lucide_flutter ou material  |
| Gráficos   | fl_chart                    |
| Fórmulas   | flutter_math_fork            |
| HTTP       | dio                         |
| Estado     | flutter_bloc + equatable    |
| Router     | go_router                   |

---

## Componentes principais

- **Sidebar** — navegação principal, logo, itens com estado active/hover
- **Topbar** — saudação, avatar, notificações
- **Timeline Card** — jornada de estudo diária, destaque no item atual, itens travados
- **Streak Card** — chamas 🔥, contador de dias, estado disabled para dias não estudados
- **Progress Card** — XP, nível, percentual de acerto
- **AI Card** — recomendação mockada, placeholder para IA futura
- **Question Card** — enunciado, imagem via CDN, alternativas, suporte a MathJax/LaTeX
- **Result Card** — nota estimada, breakdown por área, aviso de nota não oficial

---

## Regras de anúncios (plano gratuito)

Permitido:
- Coluna lateral do dashboard
- Página de resultado (após finalizar simulado)
- Histórico e listagem de simulados
- Rodapé de páginas públicas

Proibido:
- Dentro do enunciado
- Entre alternativas
- Durante o cronômetro
- Pop-ups ou intersticiais
- Qualquer posição que pareça botão ou alternativa

---

## Tema escuro (futuro)

Estrutura preparada desde o início via CSS variables no web e `ThemeData.dark()` no Flutter. Não implementado no MVP.
