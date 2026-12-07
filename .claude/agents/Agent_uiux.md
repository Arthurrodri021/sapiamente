# Agent UI/UX — Especificação Visual Extraída dos Mockups

> Documento de referência para front-end web (Angular) e mobile (Flutter).  
> Extraído das 13 telas do mockup em `Image/Desktop Web/`.  
> Toda decisão visual deve respeitar este documento como fonte de verdade.

---

## 1. Identidade Visual

### Produto
- **Nome**: SIMULADO GAME
- **Ícone**: livro + controle de videogame (emojis ou SVG)
- **Tom visual**: gamificação educacional — amigável, motivador, colorido porém limpo

---

## 2. Paleta de Cores

| Token CSS               | Hex        | Uso principal                                        |
|-------------------------|------------|------------------------------------------------------|
| `--teal`                | `#2DB5A3`  | Cor primária: botões, aba ativa, cabeçalho de cards  |
| `--teal-dark`           | `#259C8C`  | Hover de botões teal                                 |
| `--navy`                | `#1A2B40`  | Background do bloco logo, cabeçalhos escuros         |
| `--background`          | `#E8F5EF`  | Background da página (verde-sálvia claro)            |
| `--surface`             | `#FFFFFF`  | Background de cards                                  |
| `--orange`              | `#F5A623`  | Badge MOEDAS, botão FINALIZAR DESAFIO/SIMULADO       |
| `--orange-dark`         | `#D9881A`  | Hover do botão laranja                               |
| `--green-success`       | `#4CAF50`  | Etapas concluídas, check marks, progresso            |
| `--green-xp`            | `#5EC762`  | Barra de XP                                          |
| `--bronze`              | `#CD7F32`  | Badge de nível Bronze                                |
| `--silver`              | `#A8A8A8`  | Badge de nível Prata (próximo nível)                 |
| `--gold`                | `#FFD700`  | Badge de nível Ouro                                  |
| `--gray-locked`         | `#B0BEC5`  | Conquistas/etapas bloqueadas                         |
| `--text-primary`        | `#1B2A3B`  | Texto principal                                      |
| `--text-secondary`      | `#6B7A8D`  | Texto secundário, labels                             |
| `--border`              | `#D4E8E2`  | Bordas de cards                                      |
| `--nav-link-inactive`   | `#3D5166`  | Links de navegação inativos                          |

---

## 3. Tipografia

- **Família**: `Roboto` (ou `Inter` como fallback) — sans-serif, limpa
- **Alternativa mobile**: `Nunito` ou `Poppins` para mais arredondamento

| Uso                         | Tamanho  | Peso       | Transform    |
|-----------------------------|----------|------------|--------------|
| Nome do produto (logo)      | 20px     | 900        | uppercase    |
| Título de seção (card header)| 14–16px | 700        | uppercase    |
| Valor estatístico grande    | 32–40px  | 800        | —            |
| Label de stat               | 13px     | 500        | —            |
| Corpo de texto              | 14–15px  | 400        | —            |
| Botão                       | 13–15px  | 700        | uppercase    |
| Nav link                    | 15px     | 500–600    | —            |
| Nav link ativo              | 15px     | 700        | —            |
| Enunciado de questão        | 14–15px  | 400        | —            |
| Timer                       | 28–32px  | 800        | —            |

---

## 4. Layout Geral

### 4.1 Navbar (topo — fixo)
Estrutura horizontal em três blocos:

```
[ LOGO BLOCK ]  [ NAV LINKS ]  [ USER CARD ]
```

- **Altura**: ~72px
- **Background**: branco `#FFFFFF` com sombra sutil `0 2px 8px rgba(0,0,0,0.08)`
- **Z-index**: acima do conteúdo (fixo)

#### Bloco Logo (esquerda)
- Background: `--navy` (`#1A2B40`)
- Padding: 12px 20px
- Conteúdo: ícone (livro+controle) + texto em duas linhas "SIMULADO / GAME"
- Texto: branco, bold, uppercase, 18–20px
- **Largura mínima**: 160px

#### Links de Navegação (centro)
- Abas: `Início` · `Simulados` · `Desafios` · `Perfil`
- Link inativo: cor `--nav-link-inactive`, peso 500
- **Link ativo**: cor `--teal`, peso 700, sublinhado inferior 3px sólido `--teal`
- Espaçamento entre links: 40–48px
- Sem background na aba ativa (apenas sublinhado)

#### Card do Usuário (direita)
- Avatar: imagem circular ilustrada do personagem (~48px)
- Nome: `LUCAS PEREIRA` — bold, 14px, maiúsculas, cor `--text-primary`
- Level: `NÍVEL 3 (BRONZE)` — 11px, cor `--bronze`
- Próximo nível: `PRÓXIMO NÍVEL: PRATA` — 10px, cor `--text-secondary`
- Barra XP: 80px larg, 6px alt, bg cinza, fill `--green-xp`, arredondada
- XP total: `1250 XP` — teal bold, 13px, à direita da barra
- Badge moedas: background `--orange`, arredondado pill, ícone moeda + número + "MOEDAS" — branco bold

### 4.2 Área de Conteúdo
- **Background**: `--background` (`#E8F5EF`)
- **Padding**: 24px 32px abaixo da navbar
- **Gap entre cards**: 20px
- Conteúdo organizado em grid de 2 colunas (ou 3 para Simulados)

### 4.3 Fórmula do Dia (rodapé persistente)
- Barra sempre visível no bottom da área de conteúdo
- Background: `--navy` (escuro) com texto branco
- Label `FÓRMULA DO DIA` em teal/branco bold
- Fórmula em fonte matemática / LaTeX rendering
- Exemplo: Fórmula de Bhaskara

---

## 5. Cards — Estilos

### Espaçamento entre cards
- **Gap entre cards adjacentes: `16px`** — tanto vertical (entre linhas) quanto horizontal (entre colunas).
- O background da página (`#E8F5EF`) aparece como separador sage-green entre os cards.
- Mínimo aceitável: 16px. Máximo recomendado: 20px.

### Card Base
```css
background: #FFFFFF;
border-radius: 12px;
box-shadow: 0 2px 12px rgba(0,0,0,0.06);
overflow: hidden;
```

### Card Header (barra colorida)
```css
background: --teal (#2DB5A3);
color: #FFFFFF;
padding: 12px 20px;
font-size: 14px;
font-weight: 700;
text-transform: uppercase;
letter-spacing: 0.5px;
```

### Card Body
```css
padding: 20px;
```

### Card Destaque (featured)
- Background: gradiente teal `linear-gradient(135deg, #2DB5A3, #1A8A7D)`
- Texto: branco
- Ilustração à esquerda (imagem/ilustração)
- Texto/CTA à direita
- Botão interno: branco com texto teal, ou teal mais escuro

---

## 6. Botões

| Variante           | Background     | Texto   | Borda           | Uso                          |
|--------------------|---------------|---------|-----------------|------------------------------|
| Primary (teal)     | `#2DB5A3`     | branco  | none            | Iniciar, Começar, Próxima    |
| Danger (orange)    | `#F5A623`     | branco  | none            | Finalizar Simulado/Desafio   |
| Secondary (outline)| transparent   | teal    | 2px solid teal  | Voltar, Pular Questão        |
| Ghost (gray)       | `#F0F4F7`     | escuro  | none            | Ações secundárias            |

- **Border-radius**: 8px (retangular arredondado, **NÃO pill**)
- **Padding**: 10px 20px
- **Font**: 13–14px, 700, uppercase
- **Hover**: escurecer 10% + sombra sutil

---

## 7. Telas e Layouts

### 7.1 Início (Dashboard / Home)
```
┌─────────────────────────────────────────────────────┐
│ NAVBAR                                               │
├──────────────────────────┬──────────────────────────┤
│ SIMULADO EM DESTAQUE     │ RESUMO DE DESEMPENHO      │
│ (card teal 2/3 width)    │ (stats card 1/3 width)    │
│ Ilustração + ENEM 2024   │ Simulados: 25             │
│ 180 questões             │ Média: 78%                │
│ [COMEÇAR AGORA]          │ Ofensiva: 14 DIAS 🔥🔥🔥   │
│                          │ Disciplina: HUMANAS       │
├──────────────────────────┴──────────────────────────┤
│ TRILHA DE PROGRESSO (full width)                     │
│ Nodes numerados (1→2→3→4→5) com matérias            │
│ Nó atual destacado laranja, concluídos verde, locked │
├──────────────────────────┬──────────────────────────┤
│ MINHAS CONQUISTAS        │                           │
│ Grid de badges/medalhas  │                           │
└──────────────────────────┴──────────────────────────┘
│ FÓRMULA DO DIA (barra rodapé)                        │
└──────────────────────────────────────────────────────┘
```

**Stats de Desempenho:**
- Simulados Feitos: número grande bold teal
- Média: percentual bold
- Ofensiva Atual: X DIAS com ícones de fogo
- Disciplina Forte: label + badge colored

**Trilha de Progresso:**
- Container horizontal com nós circulares numerados
- Linha conectando os nós (curva/reta)
- Nó concluído: verde com ✓
- Nó atual: laranja/âmbar, destacado, avatar do usuário
- Nó bloqueado: cinza com 🔒
- Label abaixo: nome da matéria

**Grade de Conquistas:**
- Grid 6×N de ícones de medalha
- Verde = conquistada
- Cinza = bloqueada
- Teal = em foco/destaque

### 7.2 Simulados
```
┌─────────────────────────────────────────────────────┐
│ SIMULADO EM DESTAQUE (full width featured card)      │
│ ENEM 2024 - PROVA GERAL · 180 QUESTÕES              │
│ ESTUDE COM DESAFIOS · [COMEÇAR AGORA]               │
├────────────────────────────┬────────────────────────┤
│ Grid de Simulados (2 cols) │ EM ANDAMENTO            │
│ ┌──────┐ ┌──────┐         │ ENEM 2023 - 1º DIA      │
│ │ img  │ │ img  │         │ 55% RESPONDIDO          │
│ │UNICA │ │MATH  │         │ 100/180 · 2h15min       │
│ │90Q   │ │45Q   │         │ [CONTINUAR]             │
│ │[INIC]│ │[INIC]│         ├────────────────────────┤
│ └──────┘ └──────┘         │ CONCLUÍDOS              │
│ ┌──────┐                  │ Simulado Geral Fev 2024 │
│ │PORTU │                  │ 950/1000 · 175/180      │
│ │60Q   │                  │ [REVER QUESTÕES]        │
│ │[INIC]│                  │                         │
│ └──────┘                  │                         │
└────────────────────────────┴────────────────────────┘
```

**Card de Simulado (grid):**
- Ilustração no topo (imagem temática)
- Título bold
- Categoria/fase em text secondary
- X QUESTÕES em teal bold
- Botão [INICIAR] teal

**Card "Em Andamento":**
- Header teal
- Título do simulado
- Barra de progresso (%)
- X/Y questões · Tempo restante
- Botão [CONTINUAR] teal outline

### 7.3 Desafios
```
┌───────────────────────┬────────────────────────────────────────┐
│ TRILHA GRÁFICA DE     │ APLICAÇÃO DO DESAFIO ATUAL             │
│ DESAFIOS (1/3)        │ (Visualização do Nó 3)                 │
│                       ├──────────────────────┬─────────────────┤
│ Nodes visuais:        │ TEMPO: 01:34:57       │ GRADE (15 nós)  │
│ CONCLUÍDO ✓           │ QUESTÃO 1/15          │ 1  2  3  4      │
│ CONCLUÍDO ✓           │ [enunciado...]        │ 5  6  7  8      │
│ → NÓ 3 atual ←       │ [imagem opcional]     │ 9  10 11 12     │
│ DESAFIOS QUÍMICA      │ A... B ✓ C...         │ 13 14 15        │
│ NÍVEL 4               │ D...     E...         │                 │
│                       │ [VOLTAR][PRÓXIMA][...]│[FINALIZAR]      │
│ NÍVEL 5 (bloqueado)   │                       │                 │
└───────────────────────┴──────────────────────┴─────────────────┘
```

**Nós da Trilha:**
- Concluído: círculo verde sólido com ✓ branco
- Atual: círculo animado com avatar do usuário
- Bloqueado: círculo cinza com 🔒, label "NÍVEL X / XP NECESSÁRIO"
- Recompensas visíveis entre nós: "50 MOEDAS", "100 MOEDAS"

### 7.4 Simulado em Andamento (tela de questão)
```
┌─────────────────────────────────────────────────┬────────────┐
│ TEMPO RESTANTE: 01:34:57          QUESTÃO: 1/180 │GRADE (180) │
│ Prova: SIMULADO ENEM 2024 - 1ª FASE              │ 1  2  3... │
│ Progresso: [██░░░░░░░░] Respondidas: 0  Pular: 0 │ verde=resp │
├─────────────────────────────────────────────────┤ teal=atual │
│ QUESTÃO 1                                        │ cinza=n/r  │
│ [Enunciado texto...]                  [Imagem]   │            │
├─────────────────────────────────────────────────┤            │
│ A [......]   B [......] ✓   C [......]           │            │
│ D [......]               E [......]              │            │
├─────────────────────────────────────────────────┤            │
│ [< VOLTAR]  [PRÓXIMA >]  [PULAR QUESTÃO]         │[FINALIZAR] │
└─────────────────────────────────────────────────┴────────────┘
```

**Alternativas:**
- Grid 2–3 colunas de alternativas (A, B, C, D, E)
- Alternativa selecionada: background teal suave + borda teal + ícone ✓
- Alternativa não selecionada: background branco, borda cinza

**Grade de Questões (lateral):**
- Grid numérico (6 por linha para 180 questões)
- Não respondida: cinza claro
- Respondida: verde
- Atual: teal destacado
- Pulada: laranja

**Timer:**
- Fonte monospace bold grande
- Label "TEMPO RESTANTE:" teal
- Cor normal: teal escuro. Quando < 5min: laranja. Quando < 1min: vermelho

### 7.5 Perfil
```
┌──────────────────────────────────────────────────────────────┐
│ SEU PERFIL - VISÃO GERAL GAMIFICADA                          │
├──────────────────────┬──────────────┬────────────────────────┤
│ Card do Usuário      │ Stats Grid   │ GRADE DE MEDALHAS      │
│ [Avatar]             │ Simulados:12 │ & CONQUISTAS (180)     │
│ LUCAS PEREIRA        │ Média: 78%   │                        │
│ lucas.p@email.com    │ Melhor: FÍSICA│ [Grid 8x? de ícones]  │
│ [Estudante Ativo]    │ Total: 34h   │                        │
│ Nível 3 → 4          │ Streak: 8d   │ Verde=conquistada      │
│ 750/1000 XP          │ Ofensiva: 3d │ Cinza=bloqueada        │
└──────────────────────┴──────────────┴ Teal=em foco ──────────┘
│ FÓRMULA DO DIA                                               │
└──────────────────────────────────────────────────────────────┘
```

---

## 8. Componentes de Gamificação

### Badge de Nível
```
NÍVEL 3 (BRONZE)   ← cor bronze (#CD7F32)
PRÓXIMO NÍVEL: PRATA  ← cinza secundário
```

### Barra de XP
- Largura variável (100% do container)
- Altura: 6–8px
- Background: `#E0E0E0`
- Fill: `--green-xp` (#5EC762)
- Texto abaixo: `750/1000 XP`

### Badge MOEDAS
```css
background: #F5A623;
color: white;
border-radius: 20px;
padding: 6px 12px;
font-weight: 700;
font-size: 13px;
/* conteúdo: 🪙 350 MOEDAS */
```

### Ícone de Streak (fogo)
- 🔥 emojis consecutivos
- Contador "X DIAS" em laranja bold

### Nó da Trilha
- Concluído: `background: #4CAF50; border-radius: 50%;` com ✓
- Atual: `background: #F5A623;` com animação pulse
- Bloqueado: `background: #B0BEC5;` com 🔒

### Grid de Medalhas
- Cada célula: 40×40px
- ícone em SVG ou emoji temático
- Verde (`#4CAF50`) = conquistada
- Cinza (`#B0BEC5`) = bloqueada
- Teal (`#2DB5A3`) = em foco/destaque

---

## 9. Responsividade

| Breakpoint | Layout                                        |
|------------|-----------------------------------------------|
| > 1280px   | Layout completo conforme mockups              |
| 1024–1280px| Grade 2 colunas (alguns cards empilham)       |
| 768–1024px | Navbar collapsa em menu hamburguer            |
| < 768px    | Layout de coluna única, navbar mobile bottom  |

---

## 10. Ícones

- **Biblioteca web**: Lucide Angular (já instalado)
- **Emojis**: usados em streak (🔥), moedas (🪙), conquistas temáticas
- **Logo**: SVG customizado livro + controle, ou emoji 🎮📚
- **Nível**: badges ilustrativas (bronze/prata/ouro)

---

## 11. Referências de Telas (arquivos de mockup)

| Arquivo                                     | Tela                          |
|---------------------------------------------|-------------------------------|
| WhatsApp Image ... (1).jpeg                 | Início — Hero card            |
| WhatsApp Image ... (2).jpeg                 | Início — Trilha de Progresso  |
| WhatsApp Image ... (3).jpeg                 | Início — Conquistas           |
| WhatsApp Image ... (4).jpeg                 | Desafios — Trilha visual      |
| WhatsApp Image ... (5).jpeg                 | Desafios — Questão ativa      |
| WhatsApp Image ... (6).jpeg                 | Perfil — Stats                |
| WhatsApp Image ... (7).jpeg                 | Simulados — Lista             |
| WhatsApp Image ... (8).jpeg                 | Simulados — Em andamento      |
| WhatsApp Image ... (9).jpeg                 | Perfil — Grade de medalhas    |
| WhatsApp Image ... (10).jpeg                | Desafios — Trilha + Questão   |
| WhatsApp Image ... (11).jpeg                | Simulado — Tela de questão    |
| WhatsApp Image ... (12).jpeg                | Simulados — Grid de provas    |
| WhatsApp Image ... (13).jpeg                | Início — Home completo        |
