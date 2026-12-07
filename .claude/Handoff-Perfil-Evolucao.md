# Handoff — "Perfil" + Evolução de Desempenho (Desktop)

> **Para:** Claude Desktop (que está construindo o projeto Answer)
> **De:** Designer (protótipo hi-fi aprovado)
> **Escopo:** Tela de **Perfil** no novo visual ("Energetic Premium") + a aba **Evolução de Desempenho** (gráfico), que sai da tela inicial e passa a viver no Perfil como opção a consultar.
> **Complementa** `Handoff-Answer-Frontend.md`. **Backend:** só leitura (estatísticas + série temporal de acerto) — seção 7.

Fonte da verdade visual: `Answer Redesign.html` → componentes **`Perfil2`** (`ad2-pages.jsx`) e **`PerfChart`** (`ad2-perf.jsx`) + estilos em `answer-redesign.css` (blocos "PERFIL" e "EVOLUÇÃO DE DESEMPENHO").

---

## 1. Objetivo

> O gráfico de evolução **sai do Dashboard/Início** (onde ficou poluído) e passa para o **Perfil**, atrás de uma alternância de abas — uma visão opcional que o usuário abre quando quer analisar seu progresso.

A tela de Perfil ganha **duas abas**:

| Aba | Conteúdo |
|---|---|
| **Visão geral** (padrão) | Hero do usuário + Estatísticas + Medalhas + Conquistas |
| **Evolução** | Gráfico de % de acerto ao longo do tempo + cartões-resumo |

> O hero do usuário (avatar com anel, nome, nível, barra de XP) fica **sempre visível**, acima das abas. Só o miolo troca.

---

## 2. Onde entra no Angular

| Item | Local sugerido | Ação |
|---|---|---|
| Tela de Perfil | `modules/perfil` → `perfil.component` | aplicar novo layout (hero + abas) |
| Abas internas | estado local `view: 'overview' \| 'evolution'` | **NOVO** toggle (pílula) |
| Gráfico | `perfil/evolucao-chart.component` | **NOVO** componente isolado |
| Remover do Dashboard | `inicio/dashboard` | **retirar** o card "Evolução de Desempenho" de lá |
| Estilos | `_answer-theme.scss` | acrescentar blocos "PERFIL" e "EVOLUÇÃO DE DESEMPENHO" |
| Lib de gráfico | — | **não precisa** — é SVG puro (ver §5). Se já usam ngx-charts/Chart.js, ver §6. |

---

## 3. Estrutura da tela (espelhar `Perfil2`)

```
.sec-head  → kicker "Sua conta" + h1 "Perfil"
.prof-hero (sempre visível)
   ├ avatar com anel Lottie + iniciais
   └ nome · selo de nível/tier · barra "rumo ao próximo nível" (XP)
.pills  → [ Visão geral | Evolução ]   ← toggle
─ se view == overview:
   .sec-head "Estatísticas"
   .pstat-grid  → 4 cartões (XP, Acertos, Simulados, Ofensiva)
   .sum-grid (2 col):
      • bento "Medalhas · 7/12" (grade; conquistadas coloridas, bloqueadas em cinza)
      • bento "Conquistas recentes" (lista ícone+texto)
─ se view == evolution:
   <PerfChart/>   (ver §4)
```

---

## 4. Componente do gráfico (`PerfChart`)

Card bento contendo:

- **Cabeçalho** (`.perf-head`): título "Evolução de desempenho" + à direita: **média** (`Média 66%`) e **selo de tendência** (`↑ Em melhora` verde / `↓ Em queda` coral).
- **Filtro de período** (`.perf-period`): `7 dias` · `30 dias` · `Tudo` — troca a série e **recalcula** média/tendência/cartões.
- **Gráfico** (`.perf-chart` › `<svg>`): linha **suave** (curva), área com gradiente, gridlines em 0/50/100% e rótulos do eixo X. Pontos com **tooltip** no hover.
- **3 mini-cartões** (`.perf-cards`): Média no período (com Δ), Melhor sessão, nº de Sessões.

### Modelo de dados (entrada do componente)
```ts
interface PerfPoint { lbl: string; v: number; }   // v = % de acerto (0–100)
type PerfSeries = Record<'7 dias' | '30 dias' | 'Tudo', PerfPoint[]>;
```

### Derivados (cálculo no front, por período selecionado)
```
avg   = round(média dos v)
delta = último.v − primeiro.v
trend = delta >= 0 ? 'up' : 'down'
best  = max(v)
sessions = pontos.length
```

---

## 5. A curva suave (sem biblioteca)

O traçado usa interpolação **Catmull-Rom → Bézier cúbica** sobre os pontos. Reaproveitar esta função (independe de framework):

```ts
// pts: {x,y}[] já convertidos para coordenadas do viewBox
function smoothPath(pts: {x:number;y:number}[]): string {
  if (pts.length < 2) return '';
  let d = `M ${pts[0].x} ${pts[0].y}`;
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[i-1] || pts[i], p1 = pts[i], p2 = pts[i+1], p3 = pts[i+2] || p2;
    const c1x = p1.x + (p2.x - p0.x) / 6, c1y = p1.y + (p2.y - p0.y) / 6;
    const c2x = p2.x - (p3.x - p1.x) / 6, c2y = p2.y - (p3.y - p1.y) / 6;
    d += ` C ${c1x} ${c1y}, ${c2x} ${c2y}, ${p2.x} ${p2.y}`;
  }
  return d;
}
```

**Mapeamento ponto → coordenada** (viewBox `0 0 720 240`, padX=36, padTop=24, padBot=34):
```
innerW = 720 − padX*2 ;  innerH = 240 − padTop − padBot
x = padX + (i / (n-1)) * innerW
y = padTop + innerH * (1 − v/100)        // v em 0..100
```
**Área preenchida** = `pathDaLinha + " L <xÚltimo> <base> L <x0> <base> Z"`, preenchida com um `linearGradient` vertical do teal (22% → 0%).

> O SVG usa `preserveAspectRatio="none"` e largura 100% — responsivo. O tooltip é um `<div>` posicionado em % sobre o container `.perf-chart`.

---

## 6. Se preferirem uma lib de gráfico

Caso o projeto já use **ngx-charts** ou **Chart.js**, dá para reproduzir o mesmo visual:
- tipo **line/area**, curva **suave** (`curve: curveCatmullRom` no ngx-charts; `tension: 0.4` no Chart.js);
- linha e borda em `--teal-deep`; área com gradiente do `--teal` (alpha 0.22 → 0);
- eixo Y fixo **0–100%** com ticks 0/50/100; grid tracejado discreto;
- ponto destacado + tooltip no hover.

O importante é o **resultado visual** acima — a lib é detalhe de implementação.

---

## 7. Dados x Back-end — **AÇÃO NECESSÁRIA**

Tudo é **somente leitura**. Dois endpoints (ou um só com ambos os blocos):

### 7.1 Estatísticas do perfil (aba Visão geral)
`GET /perfil/resumo`

| Campo | Uso |
|---|---|
| `name`, `initials`, `level`, `tier` | hero |
| `xpCurrent`, `xpNext` | barra "rumo ao próximo nível" |
| `xpTotal`, `acertos`, `simulados`, `ofensiva` | 4 cartões de estatística |
| `medals[] { id, earned }` | grade de medalhas (7/12) |
| `achievements[] { icon, title, subtitle }` | conquistas recentes |

### 7.2 Série de evolução (aba Evolução) — **o novo dado**
`GET /perfil/evolucao?periodo=7d|30d|tudo`

Resposta:
```json
{
  "periodo": "7d",
  "pontos": [
    { "lbl": "Qui", "valor": 52 },
    { "lbl": "Sex", "valor": 60 }
  ]
}
```
> `valor` = **% de acerto** da sessão/agrupamento (0–100). O front calcula média, tendência, melhor e nº de sessões a partir disso. O backend pode entregar os 3 períodos de uma vez (objeto com `7d/30d/tudo`) para evitar idas e voltas — fica a critério.

> **Nenhuma escrita.** Enquanto o endpoint não existir, renderizar com mock (como `PERF_DATA` do protótipo).

---

## 8. Tokens / cores (do tema)

- Linha/borda do gráfico: `--teal-deep`; preenchimento: `--teal` (gradiente alpha).
- Tendência ↑: `--lime-deep` sobre `rgba(183,242,61,.18)`; ↓: `--coral-deep` sobre `rgba(255,107,94,.14)`.
- Aba ativa (pílula): fundo `--ink`, texto branco. Mini-cartões: fundo `--surface-2`.
- Tipografia de números/títulos: **Space Grotesk** (`--display`); texto: **Plus Jakarta Sans**.

---

## 9. Checklist de aceite

- [ ] O card "Evolução de Desempenho" **não aparece mais** no Dashboard/Início.
- [ ] Perfil mostra o hero (avatar+anel, nome, nível, barra de XP) sempre no topo.
- [ ] Toggle **Visão geral / Evolução** alterna o conteúdo abaixo do hero.
- [ ] Em Visão geral: estatísticas (4), medalhas (conquistadas x bloqueadas) e conquistas.
- [ ] Em Evolução: gráfico de linha **suave** com área, eixo 0–100%, rótulos e tooltip no hover.
- [ ] Filtro **7 dias / 30 dias / Tudo** troca a série e recalcula média, tendência, melhor e sessões.
- [ ] Selo de tendência fica **verde (↑)** quando o período sobe e **coral (↓)** quando cai.
- [ ] Série vem do endpoint de evolução (mock enquanto não existir); cálculo de derivados no front.
- [ ] Cores e fontes dentro dos tokens do tema.
