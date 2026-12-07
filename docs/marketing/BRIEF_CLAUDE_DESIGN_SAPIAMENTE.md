# Brief de Campanha — Sapiamente (para claude.ai/design)

> **Como usar este arquivo**
> 1. Abra o **claude.ai/design** e crie um novo projeto.
> 2. Anexe os **assets** listados na seção 2 (mascote + prints reais do web e do app).
> 3. Cole este documento inteiro como primeira mensagem e peça:
>    *"Monte a apresentação seguindo este brief, página por página, na ordem da seção 6. Depois gere as peças da seção 7."*
> 4. Itere página a página ("refaça a página 8 com o celular da esquerda mais inclinado", etc.).
>
> Tudo que estiver entre `«…»` é texto final sugerido (copy pronto para usar).

---

## 1. O produto em uma frase

**Sapiamente** é uma plataforma de simulados e estudo gamificado para **ENEM, vestibulares e concursos** — web e app Android —
com **nota TRI estimada na hora** no ENEM, explicação comentada em cada alternativa, trilhas, ofensiva, desafios e ranking.

**Público:**
- **Primário:** estudante de ENEM/vestibular (16–20 anos), estuda pelo celular, consome Reels/TikTok/Shorts.
- **Secundário:** concurseiro (20–35 anos), estuda no notebook e no celular, quer saber onde está errando.
- **Terciário (influenciador da compra):** pais/responsáveis — quem paga o Premium do estudante menor de idade.

**Diferenciais (em ordem de força para anúncio):**
1. **Nota TRI do ENEM na hora** — terminou o simulado, a nota estimada por área e total já aparece. Sem calculadora TRI por fora.
2. **Estudar vira jogo** — trilha com níveis, ofensiva diária 🔥, XP, moedas, power-ups, liga semanal e ranking.
3. **Aprende com o erro** — cada alternativa (certa e errada) tem uma explicação comentada, em tom de professor de cursinho.
4. **Revisar meus erros** — o que você erra volta para revisão até você dominar (repetição espaçada).
5. **Grátis para começar** — sem cartão; Premium remove anúncios e libera simulados ilimitados e dashboard completo.

---

## 2. Assets a anexar no claude.ai/design

### Mascote — **Sapio** (o sapo)

| Arquivo (no repositório) | Estilo | Usar em |
|---|---|---|
| `frontend/src/assets/mascote/projeto-answer-sapo-login.png` | **3D**, sentado, moletom teal, lápis + caderno, sorriso calmo | **Pose principal** — capa, hero, encerramento |
| `frontend/src/assets/mascote/projeto-answer-sapo-gamificacao.png` | Ilustração **flat**, em pé, troféu erguido, medalha no peito, ícones de chama/moeda/escudo/gráfico ao redor | Página de gamificação, peças de "conquista", stickers |
| `frontend/src/assets/mascote/projeto-answer-sapo-login-simples.png` | 3D simplificado | Ícones pequenos, avatar, rodapés |
| `*-chroma.png` (mesma pasta) | Fundo chroma | Recorte limpo se o fundo transparente der problema |
| `play-icon-512.png` / `play-feature-1024x500.png` (raiz do repo) | Ícone e banner atuais da Play Store | Referência de consistência |

**Regra do Sapio:** a **pose 3D é a assinatura da marca** (hero, capa, app). O **flat** só aparece como recurso secundário
(stickers, ícones da página de gamificação). Nunca misture os dois estilos grandes na mesma página.

**Personalidade do Sapio:** colega de estudo animado e confiante, nunca professor bravo. Comemora conquistas, encoraja na
derrota ("errou? bora revisar"), fala a língua do estudante sem forçar gíria. Expressões permitidas: sorrindo, comemorando,
focado, piscando. Nunca triste/derrotado em peça de anúncio.

### Prints reais (tire antes de começar — anúncio com tela real converte e não promete o que não existe)

**Web (1440×900, modo claro, conta com dados bonitos):**
1. Landing (`/`) — hero com o card "Sua nota estimada no ENEM".
2. Início/Dashboard — trilha de progresso + card "Continuar trilha" + ofensiva.
3. Simulado em andamento — questão com fórmula renderizada + cronômetro + grade de questões.
4. Resultado do simulado — anel de %, **nota TRI por área**, confete.
5. Desafios — Desafio do Dia / Morte Súbita / Maratona + placar com pódio.
6. Perfil → Evolução — gráfico de desempenho.

**App Android (1080×2400, barra de status limpa: bateria cheia, 09:41, sem notificações):**
1. Trilha (seleção de trilhas com níveis e a ∞ Trilha Infinita).
2. Partida na trilha — questão + alternativas + HUD de nível/power-ups.
3. Resultado com nota TRI por área.
4. Ofensiva / calendário de recompensas (modal 🎁).
5. Liga semanal / ranking.
6. Revisar meus erros.

> Se algum print não estiver disponível, peça ao claude.ai/design para **recriar a tela fielmente** usando os tokens da
> seção 3 — mas sinalize na peça como "tela ilustrativa" no arquivo de trabalho e substitua pelo print real antes de veicular.

---

## 3. Identidade visual (tokens oficiais — tema "Energetic Premium")

### Cores

| Token | Hex | Papel |
|---|---|---|
| `--teal` | `#0FB7A6` | Cor de marca, botões, destaques |
| `--teal-deep` | `#0A8C7E` | Hover, gradientes |
| `--teal-ink` | `#063A35` | Texto sobre lime |
| `--ink` | `#062421` | **"Palco escuro"** — fundo das peças de impacto |
| `--paper` | `#EAF0EA` | Fundo claro |
| `--surface` | `#FFFFFF` | Cards |
| `--lime` | `#B7F23D` | Energia, acerto, XP, CTA principal |
| `--lime-deep` | `#8AD019` | Sombra/borda do lime |
| `--coral` | `#FF6B5E` | Erro, vidas, urgência ("faltam X dias") |
| `--gold` | `#FFC53D` | Moedas, troféus, medalhas |
| `--violet` | `#8B7CF6` | Premium / Pro |

**Combinações que funcionam:**
- **Peça de impacto (anúncio):** fundo `--ink` com brilho radial `--teal` atrás do Sapio/celulares, CTA em `--lime` com texto `--teal-ink`.
- **Peça institucional/clara:** fundo `--paper`, cards `--surface`, títulos `--ink`, destaques `--teal`.
- Dourado **só** para recompensa (moeda, troféu, medalha). Coral **só** para urgência/erro. Violeta **só** para Premium.

### Tipografia
- **Títulos / números grandes:** **Space Grotesk** 700 (a nota "728,4" sempre em Space Grotesk, grande, é o herói da peça).
- **Texto:** **Plus Jakarta Sans** 400–600.
- Títulos curtos, no máximo 2 linhas; ênfase com palavra em `--lime` (no escuro) ou `--teal` (no claro).

### Linguagem gráfica
- Raio grande (16–28px), pílulas (999px), sombras suaves.
- Elementos de jogo flutuando ao redor: 🔥 chama, 🪙 moeda, ⭐ estrela, 🏆 troféu, barra de XP — em pequena escala, nunca poluindo.
- Confete sutil só em peças de "resultado/conquista".
- **Evitar:** cara de landing genérica de SaaS, banco de imagem de "estudante sorrindo com notebook", azul corporativo.

---

## 4. Estratégia de mercado (o que está funcionando para edtech/apps em 2026)

1. **Vídeo vertical curto domina o topo de funil.** Reels, TikTok e Shorts são onde o estudante está. Toda peça estática
   deve ter uma **versão 9:16** e um roteiro de 15s (seção 8).
2. **Gancho nos 2 primeiros segundos.** A primeira tela precisa do conflito: «Terminou o simulado e ainda vai abrir a calculadora TRI?»
3. **Mostrar o produto real > ilustração.** Anúncio de app que mostra a tela de verdade (mockup de celular) converte melhor e
   passa nas políticas de loja. Por isso os dois celulares são o centro das peças de app.
4. **Estilo UGC/creator.** Peças que parecem conteúdo de estudante ("POV: você descobriu sua nota do ENEM antes do gabarito oficial")
   performam melhor que anúncio "corporativo". Deixe espaço no layout para o rosto de um creator (versão com e sem).
5. **Gamificação como diferencial emocional** (modelo Duolingo): ofensiva, liga, ranking — vende **hábito**, não só conteúdo.
6. **Sem som por padrão.** Todo vídeo com legenda grande queimada na tela.
7. **Mascote como ativo de marca.** O Sapio deve aparecer em toda peça (ícone de app, assinatura no fim do vídeo, sticker).
   Mascote cria reconhecimento entre peças diferentes — é o "Duo" da Sapiamente.
8. **ASO (Play Store):** as **3 primeiras screenshots** decidem a instalação; cada uma com **um benefício em ≤ 5 palavras** no topo.
9. **Calendário importa mais que criativo:**
   - **Agora (reta final do ENEM 2026):** urgência + «treine com nota TRI na hora». Use a data oficial do INEP no countdown.
   - **Logo após o ENEM:** «Veja onde errou e comece 2027 na frente» + virada para **concursos** (demanda o ano todo).
   - **Jan–Mar:** "ano novo, rotina nova" — ofensiva e trilha diária.
   - **Abertura de editais de concurso:** peças por banca/área.
10. **Pais como público:** uma variação de copy focada em responsável («Seu filho estudando todo dia, sem você precisar cobrar»)
    — é quem paga o Premium de quem tem menos de 18.

### ⚠️ Conformidade (obrigatório revisar antes de veicular)
- **Nota "estimada", nunca "oficial".** Sempre: «nota estimada por TRI». A nota oficial é só do INEP.
  Rodapé recomendado: «Estimativa baseada em TRI. A nota oficial do ENEM é divulgada pelo INEP.»
- **Sem números inventados.** A landing atual tem métricas de exemplo ("+12 mil alunos", "4,9 ★", depoimentos).
  **Não use em anúncio** a menos que sejam reais e comprováveis (CONAR, Código de Defesa do Consumidor e políticas do Google/Meta).
- **Público menor de idade:** Meta/Google restringem segmentação de anúncios para adolescentes, e a Lei 15.211/2025
  (ECA Digital) restringe publicidade direcionada a crianças e adolescentes com base em perfilamento. Segmentar campanhas pagas
  para **18+** e pais; o alcance de menores fica por conteúdo orgânico/creators. **Validar com jurídico.**
- **Marcas de terceiros:** não usar logo do INEP/MEC nem de bancas (Cebraspe, FGV etc.) como se fossem parceiros.
  "ENEM" pode ser citado de forma descritiva.
- **App só Android hoje:** usar badge oficial "Disponível no Google Play"; para iOS, no máximo «Em breve no iPhone».
  Moldura de celular **genérica estilo Android** (punch-hole), sem iPhone/Dynamic Island.
- **Preços:** não fixar valor nas peças (é editável no admin). Usar «Comece grátis» / «Premium sem anúncios».

---

## 5. Mensagens-chave e banco de copy

**Tagline principal:** «Estude como quem joga. Passe como quem treinou.»

**Alternativas de tagline:**
- «Sua nota do ENEM na hora. Sua evolução todo dia.»
- «Simulado, nota TRI e ranking — tudo num só lugar.»
- «Estudar ficou viciante (do jeito bom).»

**Headlines por público:**

| Público | Headline | Subtítulo |
|---|---|---|
| ENEM | «Nota TRI na hora. Chega de calculadora.» | «Terminou o simulado? Sua nota estimada por área já está na tela.» |
| ENEM (reta final) | «Faltam X dias. Treine com nota de verdade.» | «Simulados no formato do ENEM com nota estimada por TRI.» |
| Vestibular | «Treine FUVEST e vestibulares como se fosse o dia da prova.» | «Cronômetro, explicação em cada alternativa e evolução por matéria.» |
| Concurso | «Descubra onde você está errando. Por matéria.» | «Simulados por área, revisão dos erros e dashboard de evolução.» |
| Gamificação | «Sua ofensiva 🔥 não pode cair hoje.» | «Trilhas, XP, liga semanal e ranking. Estudar vira hábito.» |
| Pais | «Estudo todo dia, sem precisar cobrar.» | «Seu filho evolui jogando — e você vê o progresso.» |

**CTAs:** «Começar grátis» · «Baixar no Google Play» · «Fazer meu primeiro simulado» · «Entrar na trilha»

**Selos de apoio (pílulas):** «✓ Sem cartão de crédito» · «✓ Primeiro simulado grátis» · «✓ Web e Android» · «⚡ Nota TRI na hora (ENEM)»

**Falas do Sapio (balão):** «Bora manter a ofensiva?» · «Errou? A gente revisa junto.» · «Subiu de nível! 🏆» · «728? Tá voando!»

---

## 6. Estrutura da apresentação (deck 16:9, 1920×1080)

> Uma ideia por página. Muito respiro. Sapio aparece em todas as páginas (grande na capa/hero, pequeno como "assinatura" nas demais).

### Página 1 — Capa
- Fundo `--ink` com brilho radial `--teal` ao centro-direita.
- **Sapio 3D** grande à direita, levemente de 3/4, com chama 🔥 e moedas 🪙 flutuando ao redor.
- Esquerda: wordmark **Sapiamente** (Space Grotesk 800) + tagline «Estude como quem joga. Passe como quem treinou.»
- Rodapé: «ENEM · Vestibulares · Concursos — Web e Android».

### Página 2 — O problema
- Fundo `--paper`. Três cards com ícone coral:
  «Simulado sem nota real» · «Estudo sem saber onde erra» · «Motivação que some em 3 dias».
- Sapio pequeno no canto, com expressão "pensativa/focada".

### Página 3 — A solução em 3 pilares
- Três colunas: 📝 **Simulados** (ENEM, vestibulares, concursos) · 🎮 **Gamificação** (trilha, ofensiva, liga) · 📊 **Evolução** (dashboard, revisar erros).
- Ícones grandes em círculos teal; texto de 1 linha cada.

### Página 4 — Diferencial: nota TRI na hora (página herói)
- Fundo `--ink`. Centro: o número **«728,4»** gigante em Space Grotesk `--lime`, com legenda «Sua nota estimada no ENEM».
- Abaixo, 4 barras por área (Linguagens, Humanas, Natureza, Matemática) com valores — **use os valores do print real**.
- Comparativo lado a lado: «Antes: simulado → calculadora → torcer» (cinza, riscado) × «Sapiamente: simulado → nota na tela» (lime).
- Rodapé legal: «Estimativa baseada em TRI. Nota oficial divulgada pelo INEP.»

### Página 5 — WEB: a plataforma no navegador
- **Mockup de notebook** (moldura neutra, sem marca) em leve perspectiva 3/4, tela = **print do Dashboard/Início**.
- Ao lado, 3 bullets curtos: «Trilha de progresso» · «Continue de onde parou» · «Ofensiva diária».
- Sapio sentado na borda do notebook (pose 3D), olhando para a tela.

### Página 6 — WEB: simulado e resultado
- Dois **navegadores** sobrepostos em cascata (janela de trás 85% do tamanho, deslocada para cima/esquerda):
  trás = **simulado em andamento** (questão com fórmula + cronômetro); frente = **tela de resultado** (anel % + nota TRI).
- Título: «Do primeiro clique à nota — sem sair da tela.»

### Página 7 — WEB: desafios e ranking
- Print de **Desafios** (Desafio do Dia, Morte Súbita, Maratona) em card grande + recorte do **pódio** (ouro/prata/bronze) ampliado ao lado.
- Título: «Todo dia tem um desafio. Toda semana tem uma liga.»
- Sapio flat com troféu (pose de gamificação) no canto inferior direito.

### Página 8 — APP: a composição de dois celulares (página principal do app) ⭐
**Esta é a composição-assinatura das peças de app. Siga exatamente:**

- **Fundo:** `--ink` com brilho radial `--teal` (40% opacidade) atrás dos aparelhos + leve gradiente para `--teal-ink` na base.
- **Celular A — atrás, à esquerda, levemente inclinado para a esquerda:**
  - Rotação **−8° a −12°** (topo do aparelho pende para a esquerda; sentido anti-horário).
  - Escala **~90%** do celular B; posicionado mais alto e à esquerda; **sobreposição de ~15–20%** com o celular B (fica parcialmente atrás dele).
  - Sombra mais difusa e ligeiramente mais escuro (sensação de profundidade). Opcional: blur de profundidade mínimo (1–2px).
  - Tela: **Resultado com nota TRI por área** (ou Liga semanal).
- **Celular B — à frente, centro-direita, tela totalmente de frente:**
  - **0° de rotação, sem perspectiva**, perfeitamente reto e frontal, 100% de escala — é o herói, a tela tem que ser 100% legível.
  - Sombra projetada suave e longa para baixo (`0 40px 80px rgba(0,0,0,.45)`).
  - Tela: **Trilha** (seleção de trilhas com níveis, ∞ Trilha Infinita, chama da ofensiva no topo).
- **Moldura dos aparelhos:** genérica estilo Android moderno — bordas finas, cantos arredondados, câmera punch-hole centralizada,
  cor grafite/preto. Sem logos, sem iPhone.
- **Elementos flutuantes** (pequenos, 3–5 no total, ao redor dos aparelhos): pílula «🔥 7 dias», moeda 🪙 «+40», «+20 XP» em lime,
  estrela ⭐. Alguns podem "sair" levemente da tela do celular B para dar profundidade.
- **Sapio 3D** à direita do celular B, apoiado/encostado nele, como se apresentasse o app (ou espiando por trás do celular A).
- **Texto (lado esquerdo ou topo):** «Sua trilha no bolso.» + subtítulo «Questões, ofensiva e nota TRI — no app Android.»
  + badge **"Disponível no Google Play"**.

### Página 9 — APP: telas em sequência (estilo galeria da Play Store)
- 4 celulares **todos frontais**, lado a lado, mesma altura, cada um com um benefício de ≤ 5 palavras acima:
  «Trilhas que viram jogo» · «Nota TRI na hora» · «Revise seus erros» · «Suba na liga semanal».
- Fundo alternando `--teal` e `--ink` atrás de cada aparelho (faixas verticais suaves).

### Página 10 — APP: hábito e recompensas
- **Mesma composição de dois celulares da página 8** (inclinado à esquerda atrás, frontal à frente — não espelhar,
  é a assinatura visual das peças de app). Troque só as telas:
  A (inclinado) = **calendário de recompensas 🎁**; B (frontal) = **partida com power-ups** (HUD de nível + barra de power-ups).
- Título: «Volte todo dia. O Sapio tem presente pra você.»

### Página 11 — Planos
- Dois cards: **Grátis** («Simulados básicos · Trilha · Ofensiva · com anúncios») e **Premium** em violeta
  («Sem anúncios · Simulados ilimitados · Histórico e dashboard completos»).
- **Sem preço fixo** na peça — «Comece grátis, assine quando quiser».

### Página 12 — Encerramento / CTA
- Fundo `--ink`. Sapio 3D centralizado comemorando (ou a pose flat com troféu, se ficar melhor em grande).
- «Bora começar?» + dois botões: **«sapiamente.com»** (lime) e **badge Google Play**.
- QR code para a Play Store (gerar com a URL real da loja).

---

## 7. Peças de anúncio derivadas (gerar a partir do deck)

| Peça | Formato | Conteúdo |
|---|---|---|
| Feed Instagram/Facebook | **1080×1350 (4:5)** | Composição dos 2 celulares (pág. 8) + headline + CTA |
| Feed quadrado | 1080×1080 | Nota «728,4» gigante + Sapio + «Nota TRI na hora» |
| Stories / Reels / TikTok (capa) | **1080×1920 (9:16)** | Gancho no topo (zona segura: 250px livres em cima e embaixo), 2 celulares no meio, CTA embaixo |
| Banner Play Store (feature graphic) | **1024×500** | Sapio + wordmark + «Estude como quem joga» (sem texto pequeno; nada importante nas bordas) |
| Screenshots Play Store | **1080×1920** (8 telas) | Sequência da pág. 9, 1 benefício por tela, fundo da marca |
| Thumbnail YouTube | 1280×720 | Sapio expressivo + «MINHA NOTA DO ENEM» + número grande |
| Display/Google Ads web | 300×250, 728×90, 320×100, 160×600 | Sapio + 1 frase + botão «Começar grátis» (texto mínimo) |
| LinkedIn/institucional | 1200×627 | Versão clara (`--paper`), notebook + celular frontal |

**Regras para todas as peças:** um único CTA; logo/Sapio sempre visível; texto ocupando no máximo ~20% da área;
legível em tela de celular a 50% de zoom; nada de texto essencial perto das bordas (corte de interface das redes).

---

## 8. Roteiros de vídeo curto (15s, vertical, legendado)

**A — "Calculadora TRI" (ENEM)**
1. (0–2s) Tela de simulado terminado + texto: «Terminou o simulado…»
2. (2–5s) Mão abrindo uma calculadora TRI qualquer, cara de cansado: «…e ainda vai calcular a nota?»
3. (5–10s) Corte seco para o **celular B frontal** com a nota TRI aparecendo + confete: «Na Sapiamente a nota já tá na tela.»
4. (10–15s) Sapio comemorando + «Comece grátis» + badge Google Play.

**B — "Ofensiva" (hábito)**
1. «POV: são 23:47 e sua ofensiva tá em 29 dias 🔥»
2. Responde 3 questões rápidas na trilha (acerto → +XP em lime).
3. Chama sobe para 30 + Sapio: «Salvou! Amanhã tem mais.»
4. CTA.

**C — "Revisar meus erros" (concurso)**
1. «Você erra sempre as mesmas questões?»
2. Tela de Revisar meus erros mostrando a questão voltando.
3. «O que você erra volta até você dominar.»
4. CTA.

---

## 9. Checklist antes de exportar

- [ ] Sapio presente em todas as páginas/peças (pose 3D como principal).
- [ ] Cores somente dos tokens da seção 3.
- [ ] Space Grotesk nos títulos/números; Plus Jakarta Sans no texto.
- [ ] Página 8: celular A inclinado **para a esquerda (−8° a −12°)**, atrás; celular B **perfeitamente frontal**, à frente.
- [ ] Prints reais nas telas (ou marcados como ilustrativos até a troca).
- [ ] Toda menção à nota diz **"estimada"** + rodapé do INEP quando a nota aparece grande.
- [ ] Nenhuma métrica, avaliação ou depoimento que não seja real.
- [ ] Moldura de celular Android genérica; badge oficial do Google Play; sem iPhone.
- [ ] Sem preço fixo.
- [ ] Versões 9:16, 4:5 e 1:1 de pelo menos as páginas 4 e 8.
