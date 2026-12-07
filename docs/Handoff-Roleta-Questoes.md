# Handoff — "Roleta de Questões" (Prática Gamificada)

> **Para:** Claude Desktop (que está construindo o projeto Answer)
> **De:** Designer (protótipo hi-fi aprovado)
> **Escopo:** Nova área de **prática gamificada por trilha/assunto** — sequência de questões, dificuldade adaptativa, vidas, XP, anúncios (plano Grátis) e resumo de desempenho.
> **Complementa** `Handoff-Answer-Frontend.md` — mesmos tokens, mesmas convenções.

Fonte da verdade visual: `Answer Desktop.html` → componente **`ViewRoleta`** (arquivo `ad-roleta.jsx`) + bloco **"ROLETA DE QUESTÕES"** em `answer-desktop.css`.

---

## 1. Objetivo

> "Mecanismo de perguntas da trilha/assunto selecionado: respondida uma, entra a próxima. Após vários acertos, forçar perguntas mais difíceis. Mecânica de vidas para limitar erros; sem vidas, espera um período **ou** paga para continuar. Acertos viram XP. Ao encerrar a trilha, mostrar resumo de desempenho — inclusive se o usuário sair sem finalizar. Inserir AdSense após algumas respostas; plano pago não tem anúncio."

A Roleta é um **modo de estudo solo, contínuo e viciante**, separado do Simulado (que é prova cronometrada). É uma **nova aba** na navegação principal: `Início · Roleta · Simulados · Desafios · Perfil`.

---

## 2. Onde entra no Angular

| Item | Local sugerido | Ação |
|---|---|---|
| Aba na navegação | `DNAV` / menu principal | **NOVO** item "Roleta" |
| Rota | `modules/roleta` | **NOVO** módulo com 3 estados (§3) |
| Estilos | `_answer-theme.scss` | acrescentar bloco "ROLETA DE QUESTÕES" do `answer-desktop.css` |
| Economia (vidas/XP/moedas) | serviço compartilhado `EconomyService` | reusar o que já alimenta o Perfil/Loja |
| Banco de questões | API de questões por disciplina + nível | §7 |

---

## 3. As 3 telas (máquina de estados)

O módulo tem **um único fluxo com 3 fases** (`select → play → summary`), controlado por estado local — não precisa de 3 rotas separadas.

### 3.1 `select` — Seleção de trilha (`ScreenSelect`)
- Cabeçalho com título + "pílulas de economia" (`.econ-pill`): ❤️ Vidas, ⚡ XP, 💰 Moedas.
- Grade de trilhas (`.trilha-grid`, 3 colunas) — cada `.trilha-card`:
  - emoji, nome, descrição, **barra de progresso** (`.tc-bar`), botão "Começar"/"Continuar trilha".
  - tag "Em alta" (`.tc-tag`) opcional; trilhas **bloqueadas** (`.locked`) mostram 🔒 + "Requer Nível X" e botão desabilitado.

### 3.2 `play` — Partida (`ScreenPlay`) — **o coração da mecânica**
Layout `.roleta-grid` em 2 colunas: **questão** (esq.) + **faixa de anúncio** (dir., só plano Grátis — vira 1 coluna centralizada no plano Pago: `.roleta-grid.no-ad`).

HUD (`.rl-hud`): botão **✕ sair** · **vidas** (`Hearts`) · chips de **ofensiva** ("🔥 N seguidas", aparece a partir de 2) e **XP da sessão**.
Abaixo: barra de progresso (`.rl-progress`), contador "Questão X de Y", selo de disciplina + **selo de dificuldade** (`.diff-pill` easy/med/hard), enunciado e alternativas (`.rl-opts` › `.rl-opt`).
Rodapé: botão **"Confirmar resposta"** → após confirmar, vira **feedback** (`.rl-fb` ok/no) + **"Próxima questão →"** (ou "Ver resumo" na última).

### 3.3 `summary` — Resumo de desempenho (`ScreenSummary`)
- Hero (`.summary-hero`): emoji dinâmico, "Trilha concluída!" **ou** "Resumo parcial" (se abandonou), e 4 stats: % acerto, acertos, XP ganho, moedas.
- Desempenho **por dificuldade** (`.sum-bar-row`, barras easy/med/hard).
- **Conquista dinâmica** (`.sum-ach`): 🧠 "Gênio!" (≥5 acertos seguidos) · 🆘 "Preciso de ajuda" (≥3 erros seguidos) · 🎯 "Pontaria afiada" (≥80%).
- Recompensas (XP + moedas) e botões "Continuar nesta trilha" / "Escolher outra trilha".

---

## 4. Regras de mecânica (pseudo-código)

### 4.1 Sequência e seleção da próxima questão
Respondida uma, a próxima é escolhida pela **dificuldade-alvo atual** (`diff` ∈ {0,1,2} = Fácil/Média/Difícil), pegando a questão **não usada** mais próxima desse nível:

```
firstByDiff(banco, jaUsadas, alvo):
  para offset de 0..2, tentando alvo, alvo+1, alvo-1:
    se existe questão não usada nesse nível → retorna ela
  fallback: primeira não usada
```

### 4.2 Dificuldade adaptativa (forçar mais difíceis)
```
ao ACERTAR:
  consecutivos += 1
  se diff < 2 E consecutivos >= GATILHO (default 3):
    diff += 1                       // sobe nível
    consecutivos = 0
    mostra toast "Dificuldade aumentou → {nível}"
ao ERRAR:
  consecutivos = 0                  // (e ofensiva volta a zero)
```
> `GATILHO` = `adaptTrigger` (configurável, default **3**).

### 4.3 XP
```
ganho = XP_BASE[dificuldade] + bônus_ofensiva
XP_BASE = { Fácil:10, Média:20, Difícil:30 }
bônus_ofensiva = (ofensiva >= 2) ? (ofensiva - 1) * 5 : 0
// erro = 0 XP
```
XP da sessão soma ao XP global do usuário **ao final** (`EconomyService`).

### 4.4 Vidas (mecânica liga/desliga — `livesGate`)
> Você pediu para **poder ativar só depois** que o público "viciar". Mantenha como **flag de configuração** (`livesGate`). Desligada → vidas sempre cheias, nunca bloqueia.

```
ao ERRAR (se livesGate ligado):
  vidas = max(0, vidas - 1)
  se vidas == 0: marca emptyAt = agora()

ao tentar AVANÇAR com vidas == 0:
  abre modal "Sem vidas" → 3 saídas:
    (a) ESPERAR  → timer regressivo (default 300s); ao zerar, +1 vida
    (b) PAGAR    → 50 moedas → recarrega vidas cheias
    (c) ANÚNCIO  → assistir vídeo → +1 vida
    (d) SAIR     → encerra e vai pro resumo parcial
```

### 4.5 Anúncios (AdSense — só plano Grátis)
```
showAds = (plano == 'Grátis')
- Faixa lateral fixa 300×600 (.ad-rail) durante toda a partida.
- Intersticial 720×320 (.ad-inter) a cada N respostas (adFreq, default 5);
  botão "Pular" libera após 5s; ao fechar, retoma a próxima questão.
plano 'Pago' → showAds = false (nenhum anúncio; grid vira 1 coluna).
```

### 4.6 Encerramento e abandono
```
fim natural (respondeu todas)  → resumo completo
✕ sair / sem-vidas "Sair"      → modal de confirmação → resumo PARCIAL
   (abandoned = respondidas < total)
em ambos: credita XP e moedas do que já foi feito (nada se perde).
recompensa de moedas = acertos * 4  (cashback por desempenho)
```
> **Web sem finalizar (fechar a aba):** persistir o estado da partida (ver §6) para, ao voltar, oferecer "Continuar trilha" de onde parou. No mínimo, salvar XP/moedas já creditados a cada questão.

---

## 5. Parâmetros configuráveis (vieram dos Tweaks do protótipo)

| Chave | Default | Significado |
|---|---|---|
| `plano` | `'Grátis'` | `'Grátis'` mostra anúncios; `'Pago'` não |
| `livesGate` | `true` | liga/desliga a mecânica de vidas |
| `maxLives` | `5` | vidas por sessão |
| `adFreq` | `5` | intersticial a cada N respostas |
| `adaptTrigger` | `3` | acertos consecutivos p/ subir dificuldade |
| `regenSec` | `300` | segundos para recarregar 1 vida |

> Exponha isso como **config remota / feature flags**, não hard-coded — assim dá pra ativar vidas e ajustar ritmo de anúncio sem novo deploy.

---

## 6. Dados x Back-end — **AÇÃO NECESSÁRIA**

### 6.1 Buscar questões da trilha
`GET /roleta/trilhas/{trilhaId}/questoes?nivel={facil|media|dificil}`

| Campo | Uso |
|---|---|
| `id`, `subject` | identificação / selo de disciplina |
| `statement`, `options[]` | enunciado e alternativas |
| `correctIndex` | gabarito (validar no servidor; ver segurança) |
| `difficulty` | `facil` / `media` / `dificil` |

> **Padrão de carregamento:** buscar um lote por nível e ir servindo conforme `diff` sobe. A seleção adaptativa (§4.1/4.2) roda no **front**, mas a **validação do acerto deve ocorrer no servidor** (não confie no `correctIndex` exposto ao cliente para pontuar — veja segurança).

### 6.2 Economia (vidas / XP / moedas)
Reusar o serviço que já alimenta Perfil/Loja. Operações desta tela:
- `POST /economy/xp` — somar XP da sessão.
- `POST /economy/coins` — creditar cashback (acertos×4) / debitar 50 na recarga.
- `GET/POST /economy/lives` — ler vidas + `emptyAt`; debitar no erro; recarregar (espera/pago/anúncio). **O timer de regeneração deve ser autoritativo no servidor** (cliente só exibe).

### 6.3 Progresso da trilha (retomar / "sem finalizar")
- `GET /roleta/trilhas` — lista com `% progresso` por trilha + bloqueios por nível.
- `POST /roleta/sessions` (start) / `PATCH .../sessions/{id}` (cada resposta) / `POST .../sessions/{id}/finish`.
- Persistir sessão em andamento permite **"Continuar trilha"** após fechar o site.

> **Segurança:** valide a resposta e credite XP/moedas **no servidor**. Nunca exponha `correctIndex` antes de o cliente enviar a marcação (ou aceite que é só para feedback visual e revalide). Vidas e regeneração são autoritativas no back.

---

## 7. CSS novo (copiar para o tema)

Bloco já pronto em `answer-desktop.css` — procure por **`ROLETA DE QUESTÕES`**. Principais grupos de classe:

```
Seleção:   .roleta-intro .econ-pill .trilha-grid .trilha-card (.locked) .tc-bar .tc-tag .tc-lock
Partida:   .roleta-grid(.no-ad) .roleta-main .rl-hud .rl-hearts .rl-chip(.xp/.streak)
           .diff-pill(.easy/.med/.hard) .rl-progress .rl-count .rl-tags .rl-disc
           .rl-stem .rl-opts .rl-opt(.sel/.correct/.wrong) .rl-fb(.ok/.no) .rl-toast
Anúncio:   .ad-rail .ad-slot(.tall) .ad-remove .ad-inter .ad-inter-skip
Overlays:  .rl-overlay .rl-dialog .rd-hearts .rd-timer
Resumo:    .summary-hero .sh-stat .sum-bar-row .sum-bar(.easy/.med/.hard) .sum-reward .sum-ach
```

> **Tokens adicionados ao `:root`** (não existiam no design original): `--wrong:#DD5347` e `--wrong-soft:#FBEBE9`. Os demais (teal/green/gold/sombras) reaproveitam o tema. Os emojis usados são amplamente suportados (❤️ ⚡ 💰 🔥 🔼 🧠 🎯) — evitamos 🪙 (renderiza como tofu em fontes mais antigas).

---

## 8. Estados de cor das alternativas (modo partida)

```
antes de confirmar:   .rl-opt  (+ .sel na marcada)
após confirmar:
  alternativa correta            → .rl-opt.correct  (verde, ✓)
  marcada quando errada          → .rl-opt.wrong    (vermelho, ✕)
  demais                         → .rl-opt
```
Feedback abaixo: acerto → `.rl-fb.ok` "+X XP"; erro → `.rl-fb.no` "Correta é a letra Y" (+ "−1 ❤️" se `livesGate`).

---

## 9. Checklist de aceite

- [ ] Aba "Roleta" no menu principal abre a seleção de trilhas.
- [ ] Responder uma questão traz a próxima automaticamente (sequência contínua).
- [ ] Após `adaptTrigger` acertos seguidos, a dificuldade sobe e passa a vir questão mais difícil (com aviso).
- [ ] Erro zera a ofensiva e (se `livesGate`) consome 1 vida.
- [ ] Sem vidas: modal com **esperar (timer)** · **pagar 50 moedas** · **assistir anúncio** · **sair**.
- [ ] `livesGate` desligado → nunca bloqueia (vidas cheias).
- [ ] Acertos creditam XP (base por dificuldade + bônus de ofensiva).
- [ ] Plano Grátis: faixa lateral fixa + intersticial a cada `adFreq` respostas (pular após 5s).
- [ ] Plano Pago: **nenhum** anúncio; layout em coluna única.
- [ ] Sair no meio (✕) → confirmação → **resumo parcial** com XP/moedas já creditados.
- [ ] Fechar o site sem finalizar → ao voltar, oferece "Continuar trilha".
- [ ] Resumo: % acerto, acertos, XP, moedas, desempenho por dificuldade e conquista dinâmica.
- [ ] Validação de acerto e crédito de XP/moedas/vidas **no servidor**; timer de regeneração autoritativo no back.
- [ ] Parâmetros (§5) como feature flags / config remota — não hard-coded.
- [ ] Cores dentro dos tokens do tema.
