# Answer — Design System "Energetic Premium" (regras de cores, paletas, tipografia e posicionamento)

> **Substitui** a seção "Sistema visual (tokens)" do `Handoff-Answer-Frontend.md`.
> Este é o **novo sistema de design** do redesign. Fonte da verdade visual: `Answer Redesign.html` + `answer-redesign.css`.
> Regra de ouro: **nada de cor/medida fora destes tokens.** Tudo é dirigido por CSS custom properties — troca de tema = troca do `:root`/`[data-theme]`.

---

## 1. Tipografia

| Uso | Família | Pesos |
|---|---|---|
| **Display** (números, títulos, valores gamificados) | `Space Grotesk` | 500/600/700 |
| **Texto** (corpo, labels, parágrafos) | `Plus Jakarta Sans` | 400–800 |
| Tema *Coral Editorial* troca o display por | `Playfair Display` (serif) | 600/700/800 |

Import:
```css
@import url('https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@500;600;700&family=Plus+Jakarta+Sans:wght@400;500;600;700;800&family=Playfair+Display:wght@600;700;800&family=Poppins:wght@600;700;800&display=swap');
```
Variáveis: `--font: 'Plus Jakarta Sans', system-ui, sans-serif;` · `--display: 'Space Grotesk', var(--font);`

**Escala** (px): título de página `40` · seção `24–28` · card-título `17–19` · corpo `14–15` · label/kicker `11–12` (uppercase, `letter-spacing: 0.5–1.5px`, weight 800). Números grandes sempre em `--display`, weight 700, `letter-spacing: -0.5px`.

---

## 2. Paleta base (tema padrão "Energetic")

```css
:root{
  /* superfícies */
  --paper:#EAF0EA; --paper-2:#E0E8E0; --surface:#FFFFFF; --surface-2:#F5F8F4;
  --ink:#062421; --ink-2:#0A332E;            /* "palco" escuro / texto forte */
  /* marca */
  --teal:#0FB7A6; --teal-deep:#0A8C7E; --teal-ink:#063A35;
  --lime:#B7F23D; --lime-deep:#8AD019;       /* energia / acerto / XP */
  --coral:#FF6B5E; --coral-deep:#E24B3E;     /* erro / vidas / alerta */
  --gold:#FFC53D; --gold-deep:#E0A013;       /* moedas */
  --violet:#8B7CF6;                          /* avatar / Pro */
  /* texto + linhas */
  --text:#0B201C; --text-mid:#4C615B; --text-dim:#8A9C95;
  --line:rgba(6,35,31,0.09); --line-2:rgba(6,35,31,0.14);
}
```

**Semântica de cor (memorize):**
- **Lime** = energia/sucesso → XP, acerto, barras de progresso, CTA principal.
- **Coral** = erro/perigo → resposta errada, perda de vida, excluir conta.
- **Gold** = economia → moedas, medalha de ouro, "mais popular".
- **Teal** = marca/ação neutra → seleção, ação secundária, gráficos.
- **Ink** = foco → "palco" da partida/prova, botões escuros, nav ativa.
- **Violet** = identidade → avatar e plano Pro.

---

## 3. Raios, sombras, espaçamento

```css
--r-lg:30px; --r-md:20px; --r-sm:14px;       /* cantos */
--sh-soft: 0 2px 8px rgba(6,40,35,.06), 0 12px 30px rgba(6,40,35,.07);
--sh-card: 0 4px 14px rgba(6,40,35,.08), 0 24px 50px rgba(6,40,35,.10);
--sh-pop:  0 30px 70px rgba(4,28,25,.30);    /* modais */
--sh-lime: 0 6px 22px rgba(138,208,25,.45);  /* glow de CTA lime */
--sh-glow-teal: 0 0 0 1px rgba(15,183,166,.25), 0 10px 30px rgba(15,183,166,.25);
```
Espaçamento: grid/flex com `gap` (12–22px). Cards bento: padding 18–26px. Container: ver §4.

---

## 4. Layout e posicionamento

- **Container central:** `.app { max-width:1180px; margin:0 auto; padding:0 28px 80px; }`
- **Fundo do app** (gradiente suave, fixo): `--app-bg` aplicado no `body` com `background-attachment:fixed`.
  ```css
  --app-bg:
    radial-gradient(120% 90% at 100% -10%, #e9f4d6 0%, transparent 38%),
    radial-gradient(120% 100% at -10% 0%, #d6efea 0%, transparent 42%),
    var(--paper);
  ```
- **Header (faixa full-bleed):** sticky no topo, **largura total da tela** com o conteúdo alinhado ao container. O fundo do header é o **mesmo `--app-bg`**, espelhado verticalmente (gradiente de baixo p/ cima), via pseudo-elemento:
  ```css
  .hdr{ position:sticky; top:0; z-index:40; padding:22px 0 20px; margin-bottom:6px;
        display:flex; align-items:center; gap:14px; }
  .hdr::before{ content:''; position:absolute; top:0; bottom:0; left:50%;
        transform:translateX(-50%) scaleY(-1); width:100vw; background:var(--app-bg); z-index:-1; }
  html,body{ overflow-x:hidden; }   /* evita scroll lateral do 100vw */
  ```
  Estrutura interna do header: **logo+marca** (esq.) · **nav em pílula** (centro, `margin:0 auto`) · **chips Vidas/XP/Moedas** · **avatar com anel** (dir.). A nav some abaixo de 880px; o texto da marca/usuário some abaixo de 1080px.
- **Grids responsivos:** trilhas 3 col; bento de resumo `1.3fr/1fr`; quebram para 1–2 col abaixo de 920px.
- **"Palco" escuro:** partida da Roleta e prova usam fundo `radial-gradient(120% 120% at 100% 0%, var(--stage-c1), var(--stage-c2))` com texto claro — cria foco e contraste dramático.

---

## 5. Temas (4 paletas) — `[data-theme]`

O app suporta **troca de tema** trocando só as custom properties no root (seletor `[data-theme="…"]`). Um switcher flutuante (`.theme-switch`, fixo embaixo-centro) alterna entre eles.

| Tema | `data-theme` | Marca (`--teal`) | Energia (`--lime`) | Observação |
|---|---|---|---|---|
| **Energetic** (padrão) | *(root)* | `#0FB7A6` | `#B7F23D` | claro + palco verde-escuro |
| **Royal Sunset** | `sunset` | `#0FB7A6` | `#F76B3C` (laranja) | fundo lilás/pêssego, palco roxo |
| **Coral Editorial** | `editorial` | `#FF6B5E` | `#1FA98C` | creme + serifada (Playfair), **cantos retos** (`--r-lg:16px`) |
| **Aqua Pop** | `aqua` | `#22B7E6` | `#FFD23F` | azul-céu + sol, **bem arredondado** (`--r-lg:34px`) |

Cada tema redefine: superfícies, marca, energia, coral, gold, violet, texto, linhas, `--stage-c1/2`, `--app-bg`, e (quando aplicável) `--display`/`--r-*`. Ver `answer-redesign.css` blocos `[data-theme="sunset|editorial|aqua"]` para os valores exatos.

> **No Angular:** exponha o tema como atributo no `<body data-theme="…">` (ou no host raiz) e persista a escolha (localStorage / preferência do usuário). Tudo o mais reage por CSS.

---

## 6. Padrões de componente (resumo)

- **Botões:** `.btn-lime` (CTA principal, gradiente lime + glow) · `.btn-dark` (ink) · `.btn-soft` (surface-2) · `.btn-outline` (contorno) · `.btn-teal2`.
- **Pílulas/abas:** `.pills`/`.hdr-nav` (fundo translúcido + blur; item ativo = `--ink` com texto branco).
- **Chips de status:** `.stat-chip` (header) e `.hud-chip` — pílula branca/ink com ícone Lottie + número em `--display`.
- **Cards:** `.bento` (branco, borda `--line`, `--sh-soft`, raio `--r-lg`).
- **Estados de questão:** correto → `lime` (borda+fundo translúcido) ; errado → `coral` ; selecionado → `teal`.
- **Grade de questões:** célula respondida = `teal`; **acerto = lime, erro = coral, branco = cinza** (na revisão); atual com anel teal.
- **Switches** (configurações): `.switch`/`.switch.on` (trilho teal, knob branco).

---

## 7. Checklist de fidelidade

- [ ] Fontes Space Grotesk + Plus Jakarta Sans carregadas; números sempre em display.
- [ ] Apenas tokens deste arquivo — nenhuma cor/medida "solta".
- [ ] Header full-bleed com gradiente espelhado (baixo→cima) e conteúdo alinhado ao container.
- [ ] Semântica de cor respeitada (lime=sucesso, coral=erro, gold=moeda, teal=marca, ink=foco).
- [ ] 4 temas comutáveis via `[data-theme]`, com persistência.
- [ ] Raios/sombras conforme `--r-*` e `--sh-*`.
