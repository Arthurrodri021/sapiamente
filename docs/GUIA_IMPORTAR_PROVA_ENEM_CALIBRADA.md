# Guia — Importar prova do ENEM com correção TRI **calibrada e equalizada** (microdados INEP)

Este é o passo a passo que **funciona** para deixar uma prova do ENEM com a **nota TRI na escala oficial do
INEP**: parâmetros a, b, c dos microdados (**calibração**) **+** o linking θ → escala do INEP (**equalização**),
evitando as armadilhas de duplicata que quebram a calibração.

> **A ideia em uma frase:** a nota TRI fica na escala oficial quando (1) o `question_code` da questão é o
> **`CO_ITEM`** do INEP, (2) existe um registro em `question_tri_params` (os `a,b,c`) e (3) existe um registro
> de **equalização** em `exam_area_equating` (`slope`/`intercept` por área). São **três passos**:
> **casar os códigos**, **importar os parâmetros** e **importar os coeficientes de equalização**.

> **Por que a equalização?** Só com `a,b,c` a nota sai como `500 + 100·θ` — isso é a **métrica interna** da
> calibração, **não** a escala do INEP (ex.: em MT a bruta ~640 vira ~700 na escala oficial). O passo de
> equalização faz `nota = slope·(500+100·θ) + intercept` e aproxima da nota real (r ≈ 0,99). **Sem** esse
> passo, a nota aparece como **“estimativa não equalizada”**.

> **Constante `D = 1.0`.** Os `NU_PARAM` publicados nos microdados estão nessa métrica (validado contra a
> nota oficial: r(D=1.0) ≈ 0,998). O script e o backend usam 1.0 — não confundir com o D=1.7 que a *spec de
> referência* usa para parâmetros que ela mesma calibra.

---

## 1. Pré-requisitos (arquivos)

| Arquivo | O que é | Onde consigo |
|---|---|---|
| **JSON da prova** (1 por dia) | `{ exam, questions }` com **gabarito marcado** (`answers[].correct`) e `questionCode` no padrão `ENEM_ANO_..._NNN[_ING/_ESP]` | Extraído do PDF (LeitorPdf) ou montado por LLM |
| **CSV de itens** | `ITENS_PROVA_AAAA.csv` dos **microdados do INEP** (tem `CO_ITEM`, `CO_POSICAO`, `CO_PROVA`, `TX_GABARITO`, `TP_LINGUA`, `NU_PARAM_A/B/C`) | Portal de microdados do INEP |
| **CSV de resultados** | `RESULTADOS_AAAA.csv` (ou `MICRODADOS_ENEM_AAAA.csv` nos anos antigos) — arquivo de **~2 GB** com respostas + `NU_NOTA` oficial por participante. **Só para gerar a equalização** (Passo 4) | Mesmo pacote de microdados do INEP |

O JSON **precisa ter o gabarito marcado** — é ele que o casamento usa para escolher o caderno certo.
O `RESULTADOS` precisa estar **descompactado** (`.csv`) para o script conseguir ler.

---

## 2. Passo a passo

### Passo 1 — Casar o JSON com o CSV (aba **JSON × TRI ENEM**)

1. Acesse **Admin → JSON × TRI ENEM**.
2. Suba **o(s) JSON(s)** da prova (Dia 1 e/ou Dia 2) e o **CSV** de itens.
3. Escolha o modo com o toggle **“Juntar Dia 1 + Dia 2 numa prova só (Completo)”**:
   - **Ligado** → uma prova “Completo” (185 questões).
   - **Desligado** → **provas separadas** (Dia 1 e Dia 2 viram provas distintas; o **mesmo CSV** calibra as duas).
     Se os JSONs usarem o **mesmo `examCode`** nos dois dias (ex.: `ENEM_2024` no Dia 1 e no Dia 2), o app
     acrescenta o dia automaticamente ao **Processar** (`ENEM_2024` → `ENEM_2024_D1` / `ENEM_2024_D2`),
     para que o Dia 2 não colida com o Dia 1.
4. Clique em **Processar**. Confira o relatório:
   - Dia 1 deve casar **95/95** (Linguagens + Ciências Humanas), Dia 2 **90/90** (Natureza + Matemática).
   - O casamento é **por área** — cada área tem um `CO_PROVA` diferente no microdados, e isso é tratado automaticamente.
   - Se der **0** ou muito baixo: veja *Troubleshooting → “nenhuma casou”*.
5. Para cada prova no resultado:
   - **Baixar** o JSON casado (guarde o arquivo — assim reimporta sem refazer o cruzamento), **e/ou**
   - **Abrir em Inserir provas** (leva o JSON casado + o CSV já carregados).

> Depois desse passo, cada questão ganha o campo **`coItem`** com o **`CO_ITEM`** (números, ex.:
> `140621`), e o `questionCode` original da prova é **preservado**.

### Passo 2 — Importar a prova (aba **Inserir provas**)

1. Com o JSON casado carregado no dropzone **“Arquivo de questões”**, confira o card **“Dados da prova”**
   (nome, banca, ano, dia, duração, disciplina) e ajuste se quiser.
2. Escolha a visibilidade **Publicar** (ou Rascunho) e **envie**. Importe a prova **UMA vez só**.
3. **Se aparecer o aviso “Já existe uma prova com esse código”** → clique **OK** para **substituir**
   (isso apaga a versão anterior e reimporta com os códigos limpos). Nunca deixe virar cópia.

> ⚠️ **Não importe a prova duas vezes.** Import repetido = a proteção pergunta se quer substituir. Se você
> ignorar e mandar de novo com outro código, cria uma cópia com **códigos sufixados** que **não calibra**.

### Passo 3 — Importar os parâmetros TRI (card **Correção TRI — parâmetros dos itens**)

1. Ainda em **Inserir provas**, no card **“Correção TRI — parâmetros dos itens”** (fica **sempre visível**),
   suba o **`ITENS_PROVA_AAAA.csv`**.
2. Clique em **Importar parâmetros**. Confira o resultado: **Casaram = número de questões da(s) prova(s)**,
   **Calibrados** > 0, **Sem questão** = itens do CSV que não estão no banco (normal — o CSV traz o ano inteiro).

> O import de parâmetros casa `CO_ITEM ↔ question_code` das **questões que já estão no banco**. Por isso ele
> é **independente da prova na tela** e calibra **todas** as provas do ano de uma vez (Dia 1 **e** Dia 2).
> Importe o CSV **uma vez** por ano — não precisa repetir por prova.

### Passo 4 — Gerar e importar a **equalização** (escala oficial)

Aqui você produz os coeficientes `slope`/`intercept` por área e os liga à prova. **Duas etapas:**

#### 4a. Gerar o CSV de coeficientes (script offline — **uma vez por edição**)

O cálculo processa o `RESULTADOS` de ~2 GB, então roda **fora do sistema** (não toca no banco). No terminal,
na raiz do projeto:

```bash
node scripts/tri/gerar_equacao_enem.mjs  <ITENS_PROVA_AAAA.csv>  <RESULTADOS_AAAA.csv>  eq_AAAA.csv \
     [--coprova CN=1419,CH=1383,LC=1395,MT=1407]  [--amostra 20000]  [--fonte "ENEM 2024 AZUL"]
```

- **Sem `--coprova`**, o script detecta o **caderno dominante** de cada área automaticamente (lê o arquivo
  grande 2×). Os coeficientes são ~**independentes da cor** (mesmos itens/população), então o caderno
  dominante serve. Passe `--coprova` só se quiser fixar uma cor específica.
- Ele imprime, por área, `slope intercept r rmse n`. **Alvo de qualidade:** `r ≥ 0,98`. Se algum `r` vier
  baixo, veja o *Troubleshooting*.
- Saída = um **CSV pequeno** (`area;slope;intercept;r;rmse;n`, 4 linhas: LC/CH/CN/MT).

> Roda uma vez por **edição** (ano). O mesmo `eq_AAAA.csv` serve para Dia 1, Dia 2 e a “Completo” daquele ano
> (cada área só é usada onde ela existe). Demora alguns minutos por causa do tamanho do `RESULTADOS`.

#### 4b. Importar os coeficientes na prova (admin)

1. Abra **Admin → Provas → (a prova) → Revisar** (`/admin/provas/{id}/revisar`).
2. No card **“Equalização TRI (escala oficial)”**, clique em **Enviar CSV de equalização** e escolha o
   `eq_AAAA.csv`.
3. Confira o retorno: **áreas importadas** + `slope/intercept/r/rmse` de cada uma.

> Diferente do CSV de parâmetros (que é 1×/ano e casa por `CO_ITEM`), a equalização é gravada **por prova**
> (`exam_area_equating`, chave prova+área). Importe o **mesmo** `eq_AAAA.csv` em **cada prova** daquele ano
> (Dia 1, Dia 2 e/ou Completo) — as áreas que não existem na prova são ignoradas.

### Passo 5 — Jogar e conferir

1. Inicie um **novo simulado** da prova **publicada, calibrada e equalizada**.
2. Na tela de resultado, cada área deve mostrar **“calibrado (INEP) · escala INEP”** (equalizada).
   - **“calibrado”** sem “escala INEP” = faltou importar a equalização (Passo 4) → está na métrica interna.
   - **“estimativa”** = a área caiu no sintético (não casou `CO_ITEM` ou faltou o CSV de parâmetros).

---

## 3. Ordem correta (resumo)

```
Casar (JSON × CSV)  →  Importar a prova (1x, com replace se pedir)  →  Importar o CSV de parâmetros (1x/ano)
   →  Gerar equalização (script, 1x/ano)  →  Importar o eq_AAAA.csv na prova  →  Jogar
```

- **Casar** troca os códigos por `CO_ITEM`.
- **Importar a prova** cria as questões com esses códigos.
- **Importar o CSV de parâmetros** grava `a, b, c` e liga o status **CALIBRATED** (dá o θ certo).
- **Gerar + importar a equalização** liga `slope`/`intercept` e leva o θ para a **escala oficial do INEP**.
- Só com os três é que a nota sai calibrada **e** equalizada. Sem o último, fica na métrica interna.

---

## 3.1 Provas separadas (Dia 1 e Dia 2 como provas distintas)

Para ter **cada dia como uma prova própria** (em vez de um único “Completo”):

1. **JSON × TRI ENEM:** suba os **dois JSONs** (Dia 1 e Dia 2) + o **mesmo CSV** do ano, com o toggle
   **“Juntar…” DESLIGADO**.
2. **Processar** → o resultado mostra **duas provas**, cada uma com **Baixar** e **Abrir em Inserir provas**.
   Os `examCode` saem distintos por dia (`..._D1` / `..._D2`), mesmo que o JSON use o mesmo código nos dois.
3. Importe **cada dia** (Passo 2), um de cada vez. Se pedir substituição, é porque aquele dia já existe.
4. Importe o **CSV de parâmetros UMA vez** (Passo 3): ele calibra **as duas provas** — casa por `CO_ITEM`,
   independentemente de serem provas diferentes.
5. **Equalização (Passo 4):** gere o `eq_AAAA.csv` **uma vez** (script) e importe-o em **cada dia**
   separadamente (o import é por prova). Dia 1 usa LC/CH; Dia 2 usa CN/MT; as áreas ausentes são ignoradas.
6. Jogue cada prova → calibrada **e** equalizada.

> O CSV de parâmetros é **um só** e vale para os dois dias (não importe duas vezes). O `eq_AAAA.csv` também
> é **um só**, mas o **import dele é por prova** — envie o mesmo arquivo em cada dia.

---

## 4. Regras de ouro

- **Uma prova = um import.** Se precisar refazer, **substitua** (o app pergunta) ou apague a antiga antes.
- **Guarde o “JSON casado”** (botão Baixar). Reimportar não exige refazer o cruzamento.
- **Publique a prova certa.** A prova jogada precisa estar **PUBLISHED** e ser a **calibrada** (não uma cópia).
- **CSV de parâmetros = 1x por ano.** Calibra Dia 1 e Dia 2 juntos, por `CO_ITEM`.
- **`eq_AAAA.csv` = gerado 1x por ano, mas importado por prova.** Envie o mesmo arquivo em cada dia/Completo.
- **Guarde o `eq_AAAA.csv`.** Gerar de novo exige o `RESULTADOS` de 2 GB; o CSV pronto reimporta em segundos.
- **Prova separada por dia?** Toggle “Juntar…” **desligado** no Passo 1 — o mesmo CSV calibra as duas.

---

## 5. Como conferir no banco (opcional)

```sql
-- Parâmetros importados (deve ter linhas CALIBRATED)
SELECT status, count(*) FROM question_tri_params GROUP BY status;

-- Por prova: quantas questões têm parâmetro calibrado
SELECT e.exam_code, e.status, count(q.*) AS questoes, count(tp.question_id) AS com_param
FROM exams e
JOIN questions q ON q.exam_id = e.exam_id
LEFT JOIN question_tri_params tp ON tp.question_id = q.question_id
GROUP BY e.exam_code, e.status
ORDER BY e.exam_code;
```

- A prova que você vai jogar deve estar **`PUBLISHED`** e com **`com_param` = número de questões**.
- Se `com_param = 0`, a prova **não** calibra (códigos não são `CO_ITEM`, ou o CSV não foi importado).

```sql
-- Coeficientes de equalização por prova (deve ter as áreas da prova: LC/CH no Dia 1, CN/MT no Dia 2)
SELECT e.exam_code, ae.area, ae.slope, ae.intercept, ae.r, ae.rmse
FROM exam_area_equating ae
JOIN exams e ON e.exam_id = ae.exam_id
ORDER BY e.exam_code, ae.area;
```

- Sem linhas para a prova → a nota fica **calibrada mas não equalizada** (métrica interna). Importe o
  `eq_AAAA.csv` (Passo 4b).

---

## 6. Troubleshooting

**“Nenhuma questão casou com o CSV” (0 no Passo 1)**
- Verifique se o JSON tem **gabarito marcado** (`answers[].correct`). Sem gabarito, o casamento não escolhe o caderno.
- Confirme que é o **CSV do ano certo** e que tem as colunas `CO_ITEM`, `CO_POSICAO`, `CO_PROVA`.
- Não rode o casamento **duas vezes** no mesmo JSON — na 2ª, os códigos já são `CO_ITEM` e não casam de novo.

**Nota saiu “estimativa (não calibrado)” mesmo depois de tudo**
- Você provavelmente jogou uma **cópia** (código com sufixo, ex.: `..._C29605`) em vez da calibrada.
- Rode a query da seção 5: publique a prova com `com_param = questões` e coloque as outras em `DRAFT`.
- Ou confirme que o **CSV de parâmetros foi importado** (`question_tri_params` não pode estar vazia).

**Nota veio “calibrado” mas SEM “escala INEP” (não equalizada)**
- Faltou o Passo 4: gere o `eq_AAAA.csv` (4a) e importe-o **naquela prova** (4b).
- Confirme com a query de `exam_area_equating` (seção 5): a prova precisa ter as áreas dela.
- A equalização só é aplicada em área **calibrada** (não em sintética) — resolva a calibração primeiro.

**O script imprimiu `r` baixo (< 0,98) numa área**
- **LC baixo (~0,8):** normalmente é a língua estrangeira — confirme que o `ITENS_PROVA` tem `TP_LINGUA`
  (o script separa inglês/espanhol por ela). Sem isso as 5 primeiras questões desalinham.
- **CN/MT com `rmse` alto:** alguns anos têm mais dispersão no topo da escala; ainda é uma boa estimativa.
  Tente `--amostra` maior ou fixe o caderno regular com `--coprova`.
- **`amostra insuficiente`:** o `--coprova` daquela área aponta um caderno que quase não aparece nos
  resultados. Remova o `--coprova` (deixa auto-detectar) ou corrija o código.

**O script pede/erra ao ler o `RESULTADOS`**
- Ele precisa do `.csv` **descompactado**. Em anos antigos o arquivo chama `MICRODADOS_ENEM_AAAA.csv`
  (mesmo conteúdo). O script indexa colunas **pelo nome**, então serve para os dois formatos.

**Erro 500 “duplicar valor … question_tri_params_question_id_key” no import do CSV**
- Já corrigido (o import deduplica `CO_ITEM`). Se acontecer, atualize o backend para a versão com o fix.

**“Já existe uma prova com esse código” ao importar**
- É a proteção contra duplicata. Clique **OK** para **substituir** (apaga a antiga e reimporta limpo).

**“Já existe uma prova ENEM_AAAA” ao subir o Dia 2 (provas separadas)**
- Acontecia quando os JSONs dos dois dias tinham o **mesmo `examCode`**. Já resolvido: no modo separado o
  código vira `..._D1` / `..._D2` automaticamente ao **Processar**.
- Se você reusar um **JSON casado antigo** (baixado antes do fix), **reprocesse** na aba JSON × TRI para
  gerar os códigos distintos.

---

## 7. Recomeçar do zero (limpar provas)

Se as provas embolaram (várias cópias), o mais simples é zerar só as provas e refazer:

```sql
-- Apaga TODAS as provas e o que depende delas (questões, tentativas, params TRI,
-- coeficientes de equalização, etc.). Preserva usuários, planos e progresso.
TRUNCATE TABLE exams CASCADE;
```

Depois refaça: **Passo 1 → 2 → 3 → 4 → 5**, importando cada prova **uma vez**. O `TRUNCATE ... CASCADE`
também limpa `exam_area_equating`, então reimporte o `eq_AAAA.csv` (Passo 4b) em cada prova recriada.

---

## 8. Referências no código

| Arquivo | Papel |
|---|---|
| `frontend/.../pages/json-tri/admin-json-tri.component.ts` | Aba JSON × TRI (casar, juntar/separar, baixar) |
| `frontend/.../json-tri-matcher.ts` | Casamento **por área** JSON × CSV (`matchProva`) |
| `backend/.../admin/AdminTriService.java` | Import dos parâmetros e da **equalização** (`importEquating`) |
| `scripts/tri/gerar_equacao_enem.mjs` | **Script offline** que gera o `eq_AAAA.csv` (θ por EAP D=1.0 + regressão) |
| `backend/.../exams/entity/ExamAreaEquating.java` | Coeficientes `slope`/`intercept` por prova × área (tabela `exam_area_equating`, migration V52) |
| `backend/.../exams/scoring/tri/TriEnemScoringService.java` | Correção TRI (calibrado→equalizado quando há coeficiente; senão métrica interna/sintético) |
| `backend/.../admin/AdminProvaService.java` | Import da prova, **replace** on conflito, código limpo |
| `.claude/rules/GUIA_IMPORTACAO_PROVAS_4.md` | Guia geral de importação (markup, imagens, etc.) |
| `docs/CORRECAO_TRI.md` | Funcionamento detalhado da correção TRI (calibração, sintético, equalização) |
