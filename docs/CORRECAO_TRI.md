# Correção TRI (ENEM) — Instruções, Funcionamento e Planejamento

> Documento de referência da correção por **Teoria de Resposta ao Item (TRI)** implementada na
> plataforma, no modelo logístico de 3 parâmetros (ML3/3PL) como o ENEM. Cobre os **dois modos**:
> **COM** parâmetros calibrados (CSV dos microdados do INEP) e **SEM** (estimativa sintética).
>
> Base teórica: `docs/TRI_REGRAS.md` e `docs/TRI_ANALISE_APROFUNDADA.txt`.
> Última atualização: 2026-06-19.

---

## 1. Visão geral

A nota TRI **não depende do número de acertos**, e sim do **padrão de respostas**: quais itens
(com quais parâmetros `a`, `b`, `c`) foram acertados. Dois candidatos com o mesmo total de acertos
podem ter notas diferentes (coerência pedagógica).

O cálculo é sempre o mesmo motor:

```
respostas (acertou/errou por item)  +  parâmetros do item (a,b,c)   [D = 1.0]
                          │
                          ▼
        EAP (40 pontos de quadratura, priori N(0,1))  →  θ  +  PSD
                          │
                          ▼
             nota_bruta = 100·θ + 500    (métrica interna, por área)
                          │
                          ▼   (se houver coeficientes da prova)
      nota = slope · nota_bruta + intercept   →  EQUALIZADA (escala oficial do INEP)
```

> **Constante de escala `D = 1.0`.** Os `NU_PARAM` publicados nos microdados do INEP (que importamos)
> estão nesta métrica — validado empiricamente contra a nota oficial de 2024: **r(D=1.0) ≈ 0,998** vs
> r(D=1.7) ≈ 0,982, e `a` chega a ~5 (típico de D=1.0). ⚠️ A spec de referência usa D=1.7 para os
> parâmetros que **ela mesma calibra** (a∈[0.3,3]); não confundir com os publicados. Não trocar para 1.7.

> **A causa real da nota errada era a falta de equalização (linking).** `100·θ + 500` é a **métrica
> interna** e **não** coincide com a escala oficial do INEP (ex.: MT 2024 — bruta ~640 vira ~700 oficial).
> Um passo linear por área (`slope`/`intercept`) aproxima da nota oficial (spec §4). Sem coeficientes
> para a prova, a nota fica na métrica interna e é **rotulada como estimativa não equalizada**. Ver §2.5.

A **única coisa** que muda entre "COM CSV" e "SEM CSV" é a **procedência dos parâmetros** `a,b,c`.
Por isso há uma **hierarquia de fontes** resolvida item a item:

```
1. CALIBRADO (CSV INEP)        → mais fiel (parâmetros reais)
2. SINTÉTICO (por dificuldade) → fallback p/ ENEM sem calibração (Fase A)
   (3. Calibração interna E-M  → planejado, Fase B — ver §9)
```

Cada área reporta a **procedência** (**CALIBRATED**/**SYNTHETIC**/**MIXED**) e se foi **equalizada**
(`equalized=true` → escala oficial; `false` → métrica interna/estimativa).

---

## 2. Modo COM CSV — parâmetros calibrados do INEP (mais fiel)

### 2.1 De onde vêm os parâmetros
Dos **microdados do ENEM** (INEP), arquivo `ITENS_PROVA_AAAA.csv` (parâmetros `a,b,c` publicados
a partir de 2020). Portal: gov.br/inep → Dados abertos → Microdados → Enem.

Colunas usadas (casadas pelo nome do cabeçalho): `CO_ITEM`, `TX_GABARITO`, `SG_AREA`,
`NU_PARAM_A/B/C`, `IN_ITEM_ABAN`, `CO_POSICAO`, `TX_COR`, `CO_PROVA`, `TP_LINGUA`.

### 2.2 Como os parâmetros entram no sistema
O import casa **`CO_ITEM`** (do CSV) com o **`question_code`** da questão e grava em
`question_tri_params`. Regras de classificação (TRI_REGRAS §2.2):

| Situação no CSV | Status gravado | Entra no cálculo? |
|---|---|---|
| `a>0` e `0≤c<1` válidos | `CALIBRATED` | Sim |
| `IN_ITEM_ABAN=1` | `ANNULLED` | Não (fora para todos) |
| parâmetros ausentes/ inválidos | `NOT_CALIBRATED` | Não |

> **REGRA D (crítica):** o `D` (constante de escala, default **1,0**) deve ser o MESMO usado na
> calibração dos parâmetros importados. É gravado por lote (`d_scale`).

### 2.3 Onde fazer o import (admin)
Tela **Inserir provas** → card **"Correção TRI — parâmetros dos itens"** (aparece só quando o
arquivo de questões carregado é uma prova **ENEM**). Solte o `ITENS_PROVA_AAAA.csv`; a **Fonte** é
derivada do nome do arquivo (ex.: `ITENS_PROVA_2023.csv` → "ENEM 2023").

Endpoints: `POST /api/admin/tri/import` (multipart) e `GET /api/admin/tri/summary` (ADMIN).

### 2.4 Pré-requisito de casamento (importante)
O `CO_ITEM` do INEP é o código interno do item. Para casar, a questão na plataforma precisa ter o
campo `co_item = CO_ITEM` (o `question_code` permanece com o código legível da prova; o import de
parâmetros casa por `co_item`, com fallback ao `question_code` para provas antigas). Há duas formas
de garantir isso:

- **Aba "JSON x TRI ENEM"** (recomendada) — ver §4: cruza o JSON da prova com o CSV e preenche o
  campo `coItem = CO_ITEM` automaticamente, **preservando o `questionCode` original**.
- Manualmente, montando o JSON da prova já com o campo `coItem = CO_ITEM` em cada questão.

### 2.5 Equalização — do θ à escala oficial do INEP

Ter `a,b,c` calibrados dá o θ certo, mas a nota `100·θ + 500` está na **métrica interna** — não é a
escala reportada pelo INEP. A equalização é uma transformação linear **por área**:

```
nota_oficial ≈ slope · (500 + 100·θ) + intercept
```

Os coeficientes são específicos do **caderno/edição** e obtidos **offline** (o backend nunca processa
o arquivo de microdados de ~2 GB):

1. **Gerar** com o script:
   ```
   node scripts/tri/gerar_equacao_enem.mjs <ITENS_PROVA.csv> <RESULTADOS.csv> equacao.csv \
        [--coprova CN=1484,CH=1448,LC=1460,MT=1472] [--amostra 20000] [--fonte "ENEM 2025 AMARELO"]
   ```
   O script lê os `a,b,c` dos itens, estima θ por EAP (D=1.0) numa amostra de participantes com
   `NU_NOTA`, e regride a nota oficial sobre a bruta → `area;slope;intercept;r;rmse;n`. Alvo de
   qualidade: `r ≥ 0.98`, `rmse ≤ ~16 pts` por área (spec §4.5/§9).
2. **Importar** o CSV pequeno na tela de **revisão da prova** (`/admin/provas/{id}/revisar` → card
   "Equalização TRI") ou via `POST /api/admin/tri/equating` (`examId` + `file`). Guardado em
   `exam_area_equating` (migration **V52**), upsert por (prova, área).

Sem coeficiente para a prova, a nota fica na métrica interna e é marcada `equalized=false` (estimativa).
Coeficientes de referência prontos (spec §4.5): 2024 Azul e 2025 Amarelo.

---

## 3. Modo SEM CSV — estimativa sintética por dificuldade (Fase A)

Quando **não há parâmetros calibrados** para uma prova **ENEM**, o sistema calcula uma nota
**TRI-like** com parâmetros **sintéticos**, rodando o mesmo EAP. Preserva o **espírito da TRI** (a
nota depende de QUAIS itens foram acertados / coerência), mas **não** reproduz a nota oficial.

### 3.1 Como os parâmetros sintéticos são derivados
`SyntheticTriParams`, a partir da **dificuldade** da questão:

| Parâmetro | Valor |
|---|---|
| `b` (dificuldade) | Fácil = −1,0 · Médio = 0,0 · Difícil = +1,0 |
| `a` (discriminação) | 1,0 (neutra) |
| `c` (acerto casual) | 0,2 (chute em 5 alternativas) |
| `D` (escala) | 1,0 |

### 3.2 Quando o sintético se aplica
- Só para provas **ENEM** (`examType = ENEM`).
- Só para itens **sem** parâmetro calibrado válido (itens calibrados continuam usando os reais).
- Itens **ANULADOS** ficam de fora sempre.
- Provas **não-ENEM** sem calibração **não** recebem TRI sintética — caem na estimativa por
  dificuldade / percentual já existente (Fase 5).

### 3.3 Degraus de degradação (fallback)
1. Item sem parâmetro / anulado → fora do EAP.
2. Área sem item calibrado, mas ENEM → usa sintético.
3. Poucos itens (< 5 na área) → calcula, mas marca **baixa precisão** e mostra o **PSD**.
4. Prova inteira sem nada utilizável → `triResult.applied=false` → exibe a estimativa por
   dificuldade (faixa estimada + coerência) ou o percentual simples.

---

## 4. Aba "JSON x TRI ENEM" (cruzamento automático)

Funcionalidade admin (menu **Conteúdo**) para gerar o JSON com o campo `coItem = CO_ITEM` (sem
sobrescrever o `questionCode`) sem trabalho manual.

**Fluxo:** suba o(s) **JSON(s) da prova** (Dia 1 e/ou Dia 2) + o **CSV de itens** do ano →
**Processar** → revisa o relatório → **"Abrir em Inserir provas"** (redirect manual) com o JSON
pós-processado e o CSV já carregados nos dropzones.

**Como o casamento funciona (robusto):** o CSV traz TODAS as aplicações/cores/acessibilidade do ano.
O matcher:
1. Agrupa por **`CO_PROVA`** (cada um é um caderno único).
2. Escolhe **automaticamente** o caderno cujos **gabaritos** mais casam com os do JSON, posição a
   posição — **sem precisar informar cor nem aplicação**.
3. Trata o split **Inglês/Espanhol** via `TP_LINGUA` (testa os dois mapeamentos).
4. Testa **deslocamento de posição** (Dia 1 = 1–90, Dia 2 = 91–180).

**Relatório:** mostra o caderno escolhido (`CO_PROVA`), a cor, e **"X/Y gabaritos batem"** — esse
placar é o termômetro: ~90/90 = caderno certo; baixo = gabaritos do JSON divergentes (investigar).

> Alternativa por linha de comando: `scripts/tri/gerar_co_item.mjs` (mesmo casamento, fora da UI).

---

## 5. Passo a passo recomendado (ponta a ponta)

1. Baixe os microdados do ano no INEP e extraia `DADOS/ITENS_PROVA_AAAA.csv`.
2. Tenha o JSON da prova (schema de importação, com `questions[]`).
3. Admin → **JSON x TRI ENEM**: suba o JSON + o CSV → **Processar** → confira o placar de gabaritos.
4. **Abrir em Inserir provas** → revise a prova → **Publicar**.
5. No card **Correção TRI**, confirme o import do CSV (os itens viram CALIBRADO).
6. Faça e finalize o simulado → **nota TRI por área** (calibrada).

> Sem o CSV (ou enquanto não calibra), o passo 6 já entrega a **nota TRI sintética** (Fase A) para
> provas ENEM — basta a prova existir.

---

## 6. O que aparece para o aluno (tela de resultado)

Bloco **"Nota TRI por área"** (selo ENEM · 3PL). Por área: **nota** (100·θ+500), **θ**, **PSD**,
nº de itens e um **selo de procedência**:

- **calibrado (INEP)** — parâmetros reais.
- **estimativa (não calibrado)** — sintética (borda tracejada).
- **misto** — área com itens dos dois tipos.

Avisos honestos: baixa precisão quando há poucos itens; e, no modo sintético, o texto deixa claro
que **não é a nota oficial** e sugere importar o CSV para calibrar. Cada área tem **escala própria**
— notas de áreas diferentes não são comparáveis.

---

## 7. Mapa técnico (onde está cada coisa)

### Backend — motor TRI (`com.platform.modules.exams.scoring.tri`)
| Classe | Papel |
|---|---|
| `ThreeParamLogistic` | CCI do 3PL: `P = c + (1−c)/(1+e^(−D·a·(θ−b)))` |
| `QuadratureGrid` | 40 nós em [−4,4] + pesos da priori N(0,1) normalizados |
| `EapEstimator` | θ por EAP + PSD (log-sum-exp para estabilidade) |
| `EnemScale` | `nota = 100·θ + 500` (média/desvio configuráveis) |
| `TriItem` / `TriScore` / `TriScorer` | item+resposta, resultado e orquestrador |
| `ItemStatus` | `CALIBRATED` / `NOT_CALIBRATED` / `ANNULLED` |
| `SyntheticTriParams` | parâmetros sintéticos por dificuldade (Fase A) |
| `MicrodadosTriParser` | parser do CSV de itens (header-based, latin1) |
| `TriEnemScoringService` | nota por área, hierarquia calibrado→sintético |

### Backend — dados e import
- Migration **V42** `question_tri_params` (`a,b,c,d_scale,status,area,source`).
- `QuestionTriParam` (entity) + `QuestionTriParamRepository`.
- `AdminTriService` / `AdminTriController` (`/api/admin/tri/import`, `/summary`).

### Backend — integração
- `AttemptService.finishAttempt` → `TriEnemScoringService.score(questions, correctIds, examType)`.
- `FinishAttemptResponse.TriResult { applied, areas[] }`;
  `TriAreaScore { area, score, theta, psd, itemsUsed, totalItems, lowPrecision, source }`.

### Frontend
- `modules/admin/json-tri-matcher.ts` — cruzamento JSON×CSV (parse, escolha de caderno, merge).
- `modules/admin/tri-handoff.service.ts` — ponte de arquivos para "Inserir provas".
- `modules/admin/pages/json-tri/` — aba **JSON x TRI ENEM**.
- `modules/admin/admin-tri.service.ts` + card TRI em `pages/provas/` — import do CSV.
- `modules/simulados/simulado-execucao/` — exibição da nota TRI por área.

---

## 8. Parâmetros e configuração

| Item | Valor atual | Onde |
|---|---|---|
| Pontos de quadratura | 40 em [−4,4] | `QuadratureGrid.enemDefault()` |
| Priori | N(0,1) | `QuadratureGrid` |
| Escala | média 500, desvio 100 | `EnemScale.enemDefault()` |
| Constante D (default) | 1,0 | `question_tri_params.d_scale` / `SyntheticTriParams.D` |
| Limiar de baixa precisão | 5 itens/área | `TriEnemScoringService.MIN_ITEMS_FOR_PRECISION` |
| Sintético `b` | −1 / 0 / +1 | `SyntheticTriParams` |
| Sintético `a` / `c` | 1,0 / 0,2 | `SyntheticTriParams` |

> **TODO sugerido:** externalizar limiar e mapa sintético para `app_settings` (editor do admin).

---

## 9. Planejamento — Fase B (calibração interna, fiel ao método do ENEM)

Quando houver **volume de respostas** dos alunos, calibrar `a,b,c` de verdade a partir das respostas
acumuladas (método do INEP: máxima verossimilhança marginal via **E-M Bock-Aitkin** com prioris
bayesianas — TRI_REGRAS §9 / §14.1 Opção B):

- Reusar `attempt_answers` como matriz P×I de respostas.
- Novo status `CALIBRATED_INTERNAL` + `n_respostas` + `calibrated_at`; setting
  `tri.min_respostas_calibracao` (ex.: 200/item).
- Job agendado (`@Scheduled`) que calibra itens elegíveis e os promove; começar com `c` fixo (~0,2),
  estimar `c` só com muito dado.
- Precedência final por item: **CSV INEP > calibração interna > sintético**.

Limitações honestas: sem o BNI/equalização do INEP, a escala é local (não comparável entre anos);
sinalizar isso na UI.

---

## 10. Armadilhas (NÃO fazer) — dos documentos

- ❌ Tratar `a,b,c` como pesos e somar (o INEP afirma que é errado).
- ❌ Misturar parâmetros de `D`/escalas diferentes no mesmo cálculo.
- ❌ Usar MLE pura (θ infinito em tudo-certo/tudo-errado) — usamos **EAP**.
- ❌ Comparar notas entre áreas diferentes.
- ❌ Incluir itens sem parâmetro no EAP.
- ❌ Travar a nota em [0,1000] de forma rígida.

---

## 11. Status da implementação

- [x] Motor TRI puro (3PL + EAP + PSD + escala) — testado.
- [x] Modelo de dados + import dos microdados (CSV).
- [x] Integração no `finishAttempt` por área + fallback.
- [x] Aba JSON x TRI ENEM (cruzamento automático por `CO_PROVA`/gabarito).
- [x] **Fase A** — estimativa sintética sem CSV (procedência rotulada).
- [ ] Fase B — calibração interna (E-M) a partir das respostas.
- [ ] Externalizar limiar/mapa sintético para `app_settings`.

Cobertura: backend ~404 testes / frontend ~196 testes verdes.
