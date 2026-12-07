# Handoff COMPLETO — Redesign Visual do Answer (Desktop)

> **Para:** Claude Desktop (projeto Answer, Angular)
> **De:** Designer
> **Objetivo:** Aplicar o **redesign visual completo "Energetic Premium"** a TODAS as telas e subpáginas do Answer, **incluindo as animações Lottie**, **sem quebrar nenhuma funcionalidade já implementada no back-end**.
> **Acompanha:** `Answer-Design-System.md` (regras de cor/tipografia/posicionamento — **leia primeiro**) e o protótipo `Answer Redesign.html` + `answer-redesign.css` (especificação visual exata).

---

## 0. Princípio-mestre

> **Mudança SOMENTE de apresentação.** Trocam-se `*.component.html` e `*.component.scss` (+ um partial de tema). **Não** se altera `*.component.ts`, **services**, **models**, **guards**, **interceptors**, rotas de API ou contratos. Onde o protótipo usa dados mock, **ligar nos services/models que já existem**. Campos que ainda não existem no back estão marcados com ⚠️ na §9 (criar TODO, não inventar contrato).

Arquivos do protótipo (fonte da verdade):
| Arquivo | Papel |
|---|---|
| `answer-redesign.css` | **folha canônica** — tokens, 4 temas, todas as classes |
| `ad2-roleta.jsx` | Header + fluxo Roleta (seleção/partida/resumo) |
| `ad2-pages.jsx` | Início, Simulados (lista), Desafios, Perfil, Loja, Trilha |
| `ad2-simulados.jsx` | Simulado funcional (prova/resultado/rever) |
| `ad2-perf.jsx` | gráfico "Evolução de desempenho" (Perfil) |
| `ad2-config.jsx` | aba "Configurações" (Perfil) |
| `ad-lottie.jsx` + `lottie-assets.js` | wrapper Lottie + animações |

---

## 1. Como aplicar (passo a passo)

1. **Tema:** copie `answer-redesign.css` para `src/styles/_answer-theme.scss` e importe no `styles.scss`. Contém `:root` (tokens) + `[data-theme]` (4 temas) + todas as classes. Veja `Answer-Design-System.md`.
2. **Fontes:** adicione o `@import` do Google Fonts (Space Grotesk + Plus Jakarta Sans + Playfair + Poppins).
3. **Por tela:** abra a `View`/componente do protótipo, **traduza o JSX → template Angular** do componente equivalente, trocando mock por bindings dos models existentes.
4. **Lottie:** instale a lib e crie um componente `<app-lottie name="…">` (§7).
5. **Tema comutável:** `<body [attr.data-theme]="theme">`, persistir escolha.
6. **Backend:** validar que cada ação (continuar simulado, finalizar, resgatar desafio, comprar, salvar perfil) chama o **mesmo service de antes**.

---

## 2. HEADER (global)

Faixa **full-bleed** sticky (largura total da tela, conteúdo alinhado ao container). Fundo = `--app-bg` espelhado verticalmente (ver §4 do Design System).

Estrutura (esq→dir): **logo (mascote sapo) + "Answer / Simulados ENEM"** · **nav em pílula** (`Início · Roleta · Simulados · Desafios · Perfil`) · **chips animados Vidas / XP / Moedas** · **avatar com anel Lottie + nome/nível**.

- Os 3 chips usam **Lottie** (coração, faísca XP, moeda) — §7.
- Clique no chip de moedas → Loja; no avatar → Perfil; no logo → Início.
- Responsivo: nav some <880px; textos da marca/usuário somem <1080px. **Nunca** mexer nos dados do header ao navegar.

---

## 3. INÍCIO (Dashboard)

> **Atenção:** o Início foi **enxugado**. NÃO incluir: as caixas "XP total" e "Moedas" ao lado de "Continuar trilha" (redundantes com o header), nem a seção "Atalhos/O que vamos estudar" (redundante com a nav). O **gráfico de evolução foi REMOVIDO daqui** e vive no Perfil (§6.2).

Conteúdo (ordem):
1. **Saudação** — kicker + "Olá, {nome} 👋" + subtítulo de progresso.
2. **Card escuro "Continuar trilha"** (full-width, palco escuro): matéria/módulo, barra de progresso lime, CTA `Retomar agora ▸` → abre a Roleta/execução onde parou.
3. **Trilha de progresso** — board de jornada (`Trail2`): nós (done/current/locked), presentes, e **animações** (anel pulsante no nó atual + faíscas), que **escala como unidade** (sem ícones soltos).

Card "Missão do dia" opcional (claim → Desafios).

---

## 4. ROLETA DE QUESTÕES (prática gamificada)

Fluxo de 3 fases (estado local `select → play → summary`).

### 4.1 Seleção
Grid de **trilhas** (cards com topo colorido, emoji, progresso lime, CTA). Trilhas bloqueadas mostram 🔒 + "Requer Nível X". Card de **ofensiva diária** (Lottie chama).

### 4.2 Partida (palco escuro)
- **Topo (perto da questão):** só **botão fechar (✕)** + **barra de progresso** + contador `pos/total` + chip de **ofensiva** quando ≥2 seguidas. ⚠️ **NÃO** repetir vidas/XP aqui (ficam só no header).
- Selo de disciplina + **selo de dificuldade** (Fácil/Média/Difícil).
- **Alternativas em GRID de 2 colunas** (`.s-opts.grid`) — agrupadas, não uma por linha; 1 coluna < 620px.
- Confirmar → feedback (acerto **lime** / erro **coral**) → Próxima.
- **Dificuldade adaptativa:** após N acertos seguidos (gatilho, default 3) sobe o nível e avisa por toast.
- **Vidas:** erro consome 1 vida (mecânica `livesGate`, configurável); sem vidas → modal (esperar timer / pagar 50 moedas / assistir anúncio / sair).
- **XP:** base por dificuldade (10/20/30) + bônus de ofensiva.

### 4.3 Resumo
Hero escuro com **confete (Lottie)** + **anel de % de acerto**, tiles (XP, moedas, acertos), **barras por dificuldade**, **troféu Bronze/Prata/Ouro (Lottie)** conforme desempenho e **conquista dinâmica** (Gênio/Bora revisar/Pontaria). Botões: continuar / outra trilha.

> Regras de negócio detalhadas (adaptativa, vidas, anúncios, abandono) já estão em `Handoff-Roleta-Questoes.md` — **continuam válidas**, só muda a pele.

---

## 5. SIMULADOS (provas completas) — **funcionalidades preservadas**

Fluxo: **lista → execução → resultado → rever**. Tudo no novo visual; a lógica de tentativa/persistência é a **mesma do back**.

### 5.1 Lista
Filtros `Todos / Em andamento / Concluídos`. **Card "Em andamento"** (palco escuro) com barra + `Continuar ▸` que retoma **na questão salva** (já existe no back). Grid de **Disponíveis** (`Iniciar simulado`) e **Concluídos** (troféu Lottie + nota + `Rever questões`).

### 5.2 Execução (prova)
Layout 2 colunas: **questão** (enunciado + alternativas A–E selecionáveis) + **grade lateral** (respondidas em teal, atual com anel) + **timer regressivo** (fica coral perto do fim) + navegação Anterior/Próxima + `Finalizar`. Persistir progresso (questão atual + respostas + tempo) — **reusar o contrato de tentativa existente**.

### 5.3 Resultado
Anel de % + confete, **nota /1000**, **troféu** por faixa, desempenho **por área**. Botão `Rever questões`.

### 5.4 Rever questões (gabarito)
- **Erro:** alternativa marcada em **vermelho** + célula da grade em **vermelho**; alternativa correta em **verde**. Branco = cinza.
- Filtros `Todas / Só erros / Só acertos` (esmaecem a grade e restringem a navegação).
- Resumo (% acerto, acertos, erros).
- **Backend (só leitura):** o endpoint de revisão precisa devolver, por questão, `correctIndex` (gabarito) + `selectedIndex` do usuário (ou null). Detalhe em `Handoff-Rever-Questoes.md` — **continua válido**.

---

## 6. PERFIL (com 3 abas)

Hero do usuário (avatar + **anel Lottie**, nome, nível/tier, barra "rumo ao próximo nível") **sempre visível** acima de uma pílula de abas: **`Visão geral` · `Evolução` · `Configurações`**.

### 6.1 Visão geral
**Estatísticas (4 caixas):** `Acertos` · `Simulados concluídos` · `Ofensiva` (mostra "X dias") · `Estudo total` (horas). ⚠️ **Removida** a caixa "XP total". Abaixo: **Medalhas** (grade; conquistadas coloridas + bloqueadas em cinza, brilho na mais recente) e **Conquistas recentes**.

### 6.2 Evolução (gráfico) — **veio do Início**
Card bento com **gráfico de linha suave** (% de acerto no tempo), área com gradiente, eixo 0–100%, **tooltip** no hover, **filtro de período** (7 dias / 30 dias / Tudo) e 3 mini-cards (média, melhor, sessões). Selo de tendência ↑verde/↓coral. Curva via Catmull-Rom (SVG puro — sem lib). Detalhe técnico + endpoint `GET /perfil/evolucao?periodo=…` em `Handoff-Perfil-Evolucao.md`.

### 6.3 Configurações — **NOVA subpágina**
Duas colunas:
- **Dados da conta:** alterar **foto** (avatar + "Alterar foto", JPG/PNG até 2 MB), **nome**, **e-mail** + `Salvar alterações` (mostra "✓ Salvo").
- **Alterar senha:** senha atual / nova / confirmar + `Atualizar senha`.
- **Preferências (switches):** **Notificações**, **Modo escuro**, **Alto contraste**.
- **Conta:** termos de uso, sair, **excluir conta** (botão coral de perigo).

> **Backend (Perfil/Config):** reusar os services existentes de usuário/auth — `PATCH /perfil` (nome, e-mail, foto via upload), `PATCH /perfil/senha`, `PATCH /perfil/preferencias` (notif/dark/contrast). Se algum não existir, criar TODO. **Modo escuro/alto contraste** devem persistir a preferência (e podem reusar o mecanismo de `[data-theme]`).

---

## 7. ANIMAÇÕES LOTTIE — **obrigatório no handoff**

O sistema usa **lottie-web** para microanimações em tempo real. Não recriar com GIF/CSS.

### 7.1 Setup (Angular)
```bash
npm i lottie-web        # (ou ngx-lottie + lottie-web)
```
Componente wrapper (equivale a `ad-lottie.jsx`):
```ts
@Component({ selector:'app-lottie', template:`<div #box class="lottie"></div>` })
export class LottieComponent implements AfterViewInit, OnDestroy {
  @Input() name!: string;        // chave em LOTTIE_ASSETS
  @Input() loop = true; @Input() autoplay = true; @Input() speed = 1;
  @ViewChild('box') box!: ElementRef; private anim?: AnimationItem;
  ngAfterViewInit(){
    this.anim = lottie.loadAnimation({
      container:this.box.nativeElement, renderer:'svg', loop:this.loop,
      autoplay:this.autoplay, animationData: structuredClone(LOTTIE_ASSETS[this.name]),
    });
    this.anim.setSpeed(this.speed);
  }
  ngOnDestroy(){ this.anim?.destroy(); }
}
```
As animações ficam em `lottie-assets.js` (objeto `window.LOTTIE`) — converta para um `lottie-assets.ts` (`export const LOTTIE_ASSETS = {…}`) ou sirva os `.json` de `/assets/lottie/`. Os JSONs individuais estão em `lottie/*.json`. **Podem ser trocados por arquivos do LottieFiles** (mesmas chaves).

### 7.2 Onde cada animação entra
| Chave | Onde |
|---|---|
| `heart` | chips de Vidas (header, HUD, modal sem-vidas) |
| `xp` | chips/tiles de XP, recompensas, meta |
| `coin` | chips/tiles de Moedas, Loja, recompensas |
| `flame` | ofensiva (Início, Roleta, Desafios) |
| `ring` | anel ao redor do avatar (header, Perfil) e nó atual da trilha |
| `sparkle` | faíscas na trilha e na medalha mais recente |
| `confetti` | hero de resumo (Roleta) e de resultado (Simulado) — `loop=false` |
| `trophyGold` / `trophySilver` / `trophyBronze` | resumos e simulados concluídos |
| `medal` | (opcional) grade de medalhas |

> Respeitar `prefers-reduced-motion`: se ativo, renderizar o frame final estático.

---

## 8. TRILHAS / BOARDS animados (Início + Desafios)

O board de jornada (`Trail2`) **escala como unidade** (um wrapper com `transform: scale()` proporcional à largura) para os ícones (nós, presentes, faíscas) **nunca saírem do lugar**. Segmento ativo "flui" (dash animado), nó atual com **anel Lottie**. Use o mesmo componente para a Trilha de Progresso (Início) e a Trilha de Desafios.

---

## 9. Dados x Back-end (mapa rápido)

**Manter intacto** (já funciona): autenticação, dashboard, tentativa de simulado (iniciar/continuar/finalizar/persistir), banco de questões, gabarito de revisão, economia (XP/moedas/vidas), desafios (progresso/resgate), loja (compra), perfil (dados).

**Acréscimos ⚠️ (criar TODO se não existirem):**
| Campo/endpoint | Uso |
|---|---|
| `user.lives` / `user.livesMax` / regen | mecânica de vidas da Roleta |
| `user.xpToNextLevel` | barra "rumo ao próximo nível" |
| `GET /perfil/evolucao?periodo=` | gráfico de evolução (pontos `{lbl, valor}`) |
| `user.studyHours` | caixa "Estudo total" |
| `user.completedSimCount` | caixa "Simulados concluídos" |
| `PATCH /perfil/preferencias` | notificações / modo escuro / alto contraste |
| revisão devolve `correctIndex` + `selectedIndex` | cores do gabarito |

---

## 10. Checklist de aceite (geral)

- [ ] Tema `_answer-theme.scss` aplicado; fontes Space Grotesk + Plus Jakarta carregadas.
- [ ] Header full-bleed (gradiente baixo→cima), chips Lottie, responsivo.
- [ ] Início enxuto (sem XP/Moedas ao lado do "Continuar", sem "Atalhos", sem gráfico).
- [ ] Roleta: alternativas em grid 2 col, sem vidas/XP perto da questão, adaptativa + vidas + resumo com troféu/confete.
- [ ] Simulados: continuar onde parou, prova com timer/grade, resultado, **rever com erro=vermelho na alternativa E na grade**.
- [ ] Perfil: 3 abas (Visão geral / Evolução / Configurações); estatísticas atualizadas (Acertos, Simulados concluídos, Ofensiva "X dias", Estudo total); sem "XP total".
- [ ] Configurações: editar nome/e-mail/foto, trocar senha, toggles (notif/dark/contraste).
- [ ] Loja: pacotes com moeda Lottie + Pro.
- [ ] **Lottie** funcionando em todos os pontos da §7.2 (com fallback reduced-motion).
- [ ] 4 temas comutáveis por `[data-theme]`, com persistência.
- [ ] **Nenhuma quebra de contrato de API** — services/models/guards intactos.
- [ ] Nenhuma cor/medida fora dos tokens de `Answer-Design-System.md`.
